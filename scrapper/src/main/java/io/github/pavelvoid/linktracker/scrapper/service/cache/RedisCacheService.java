package io.github.pavelvoid.linktracker.scrapper.service.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.properties.CacheProperties;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RedisCacheService implements LinksCacheService {

    private static final String CACHE_KEY_PREFIX = "links:";
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final CacheProperties cacheProperties;

    @Override
    public ListLinksResponse getFromCache(long chatId) {
        if (!cacheProperties.isEnabled()) {
            return null;
        }

        try {
            String key = getCacheKey(chatId);
            String cachedValue = redisTemplate.opsForValue().get(key);

            if (cachedValue != null) {
                log.atDebug()
                        .addKeyValue("event", "cache_hit")
                        .addKeyValue("chatId", chatId)
                        .log("Кэш попадание для списка ссылок");
                return objectMapper.readValue(cachedValue, ListLinksResponse.class);
            }

            log.atDebug()
                    .addKeyValue("event", "cache_miss")
                    .addKeyValue("chatId", chatId)
                    .log("Кэш промах для списка ссылок");
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue("event", "cache_get_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при получении данных из кэша");
        }

        return null;
    }

    @Override
    public void putInCache(long chatId, ListLinksResponse response) {
        if (!cacheProperties.isEnabled()) {
            return;
        }

        try {
            String key = getCacheKey(chatId);
            String value = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(key, value, cacheProperties.getTtl(), TimeUnit.MILLISECONDS);

            log.atDebug()
                    .addKeyValue("event", "cache_put")
                    .addKeyValue("chatId", chatId)
                    .addKeyValue("ttlMs", cacheProperties.getTtl())
                    .log("Данные добавлены в кэш");
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue("event", "cache_put_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при добавлении данных в кэш");
        }
    }

    @Override
    public void invalidateCache(long chatId) {
        if (!cacheProperties.isEnabled()) {
            return;
        }

        try {
            String key = getCacheKey(chatId);
            Boolean deleted = redisTemplate.delete(key);

            log.atDebug()
                    .addKeyValue("event", "cache_invalidate")
                    .addKeyValue("chatId", chatId)
                    .addKeyValue("deleted", Boolean.TRUE.equals(deleted))
                    .log("Кэш инвалидирован");
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue("event", "cache_invalidate_error")
                    .addKeyValue("chatId", chatId)
                    .setCause(e)
                    .log("Ошибка при инвалидации кэша");
        }
    }

    @Override
    public boolean isCacheEnabled() {
        return cacheProperties.isEnabled();
    }

    private String getCacheKey(long chatId) {
        return CACHE_KEY_PREFIX + chatId;
    }
}
