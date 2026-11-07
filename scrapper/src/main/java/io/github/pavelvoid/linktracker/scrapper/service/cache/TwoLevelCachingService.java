package io.github.pavelvoid.linktracker.scrapper.service.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.properties.CacheProperties;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Primary
@Service
@ConditionalOnProperty(name = "app.cache.l1.enabled", havingValue = "true", matchIfMissing = true)
public class TwoLevelCachingService implements LinksCacheService {

    private static final String CACHE_KEY_PREFIX = "userLinks::";
    private static final String EVENT = "event";
    private static final String CHAT_ID = "chatId";
    private static final String CACHE_LEVEL = "cacheLevel";

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final CacheProperties cacheProperties;

    private final Cache<String, ListLinksResponse> l1Cache;

    public TwoLevelCachingService(
            RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper, CacheProperties cacheProperties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.cacheProperties = cacheProperties;

        this.l1Cache = Caffeine.newBuilder()
                .maximumSize(cacheProperties.getL1().getMaxSize())
                .expireAfterWrite(cacheProperties.getL1().getTtlMinutes(), TimeUnit.MINUTES)
                .recordStats()
                .build();
    }

    @Override
    public ListLinksResponse getFromCache(long chatId) {
        if (!cacheProperties.isEnabled()) {
            return null;
        }

        String key = getCacheKey(chatId);

        try {
            ListLinksResponse cachedValue = l1Cache.getIfPresent(key);
            if (cachedValue != null) {
                log.atDebug()
                        .addKeyValue(EVENT, "cache_hit")
                        .addKeyValue(CHAT_ID, chatId)
                        .addKeyValue(CACHE_LEVEL, "L1")
                        .log("Попадание в кэш L1 для ссылок");
                return cachedValue;
            }

            if (cacheProperties.getL2().isEnabled()) {
                String redisValue = redisTemplate.opsForValue().get(key);
                if (redisValue != null) {
                    ListLinksResponse response = objectMapper.readValue(redisValue, ListLinksResponse.class);
                    l1Cache.put(key, response);
                    log.atDebug()
                            .addKeyValue(EVENT, "cache_hit")
                            .addKeyValue(CHAT_ID, chatId)
                            .addKeyValue(CACHE_LEVEL, "L2")
                            .log("Кэш L2 поврежден, L1 пополнен");
                    return response;
                }
            }

            log.atDebug()
                    .addKeyValue(EVENT, "cache_miss")
                    .addKeyValue(CHAT_ID, chatId)
                    .log("Кэш L1 и L2 отсутствует.");
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue(EVENT, "cache_get_error")
                    .addKeyValue(CHAT_ID, chatId)
                    .setCause(e)
                    .log("Ошибка извлечения из двухуровневого кеша");
        }

        return null;
    }

    @Override
    public void putInCache(long chatId, ListLinksResponse response) {
        if (!cacheProperties.isEnabled()) {
            return;
        }

        String key = getCacheKey(chatId);

        try {
            if (cacheProperties.getL1().isEnabled()) {
                l1Cache.put(key, response);
                log.atDebug()
                        .addKeyValue(EVENT, "cache_put")
                        .addKeyValue(CHAT_ID, chatId)
                        .addKeyValue(CACHE_LEVEL, "L1")
                        .log("Данные помещаются в кэш L1");
            }

            if (cacheProperties.getL2().isEnabled()) {
                String value = objectMapper.writeValueAsString(response);
                long ttlMillis =
                        TimeUnit.MINUTES.toMillis(cacheProperties.getL2().getTtlMinutes());
                redisTemplate.opsForValue().set(key, value, ttlMillis, TimeUnit.MILLISECONDS);
                log.atDebug()
                        .addKeyValue(EVENT, "cache_put")
                        .addKeyValue(CHAT_ID, chatId)
                        .addKeyValue(CACHE_LEVEL, "L2")
                        .addKeyValue("ttlMinutes", cacheProperties.getL2().getTtlMinutes())
                        .log("Данные помещаются в кэш L2");
            }
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue(EVENT, "cache_put_error")
                    .addKeyValue(CHAT_ID, chatId)
                    .setCause(e)
                    .log("Ошибка помещения данных в двухуровневый кеш");
        }
    }

    @Override
    public void invalidateCache(long chatId) {
        if (!cacheProperties.isEnabled()) {
            return;
        }

        String key = getCacheKey(chatId);

        try {
            if (cacheProperties.getL1().isEnabled()) {
                l1Cache.invalidate(key);
                log.atDebug()
                        .addKeyValue(EVENT, "cache_invalidate")
                        .addKeyValue(CHAT_ID, chatId)
                        .addKeyValue(CACHE_LEVEL, "L1")
                        .log("Кэш L1 недействителен");
            }

            if (cacheProperties.getL2().isEnabled()) {
                Boolean deleted = redisTemplate.delete(key);
                log.atDebug()
                        .addKeyValue(EVENT, "cache_invalidate")
                        .addKeyValue(CHAT_ID, chatId)
                        .addKeyValue(CACHE_LEVEL, "L2")
                        .addKeyValue("deleted", Boolean.TRUE.equals(deleted))
                        .log("Кэш L2 недействителен");
            }
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue(EVENT, "cache_invalidate_error")
                    .addKeyValue(CHAT_ID, chatId)
                    .setCause(e)
                    .log("Ошибка аннулирования двухуровневого кэша.");
        }
    }

    @Override
    public boolean isCacheEnabled() {
        return cacheProperties.isEnabled();
    }

    public void invalidateL1Only(long chatId) {
        if (!cacheProperties.getL1().isEnabled()) {
            return;
        }

        String key = getCacheKey(chatId);
        l1Cache.invalidate(key);
        log.atDebug()
                .addKeyValue(EVENT, "cache_invalidate_l1_via_push")
                .addKeyValue(CHAT_ID, chatId)
                .log("Кэш L1 признан недействительным из-за отслеживания BCAST");
    }

    private String getCacheKey(long chatId) {
        return CACHE_KEY_PREFIX + chatId;
    }
}
