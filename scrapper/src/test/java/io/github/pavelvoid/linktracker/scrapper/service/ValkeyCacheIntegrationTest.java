package io.github.pavelvoid.linktracker.scrapper.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.scrapper.IntegrationTestBase;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.properties.CacheProperties;
import io.github.pavelvoid.linktracker.scrapper.service.cache.RedisCacheService;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
@DisplayName("Valkey Integration Tests")
class ValkeyCacheIntegrationTest extends IntegrationTestBase {

    @Container
    static final GenericContainer<?> VALKEY =
            new GenericContainer<>(DockerImageName.parse("valkey/valkey:7.2.5")).withExposedPorts(6379);

    @DynamicPropertySource
    static void setProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", VALKEY::getHost);
        registry.add("spring.data.redis.port", () -> VALKEY.getMappedPort(6379));
    }

    @Autowired
    private RedisCacheService cachingService;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private CacheProperties cacheProperties;

    private final long testChatId = 12345L;
    private ListLinksResponse testResponse;

    @BeforeEach
    void setUp() {
        testResponse = new ListLinksResponse(
                List.of(
                        new LinkResponse(1L, "https://github.com/example", List.of("tag1")),
                        new LinkResponse(2L, "https://stackoverflow.com/q/123", List.of("tag2"))),
                2);
    }

    @Test
    @DisplayName("Should cache GET links response in both L1 and L2")
    void shouldCacheGetLinksResponse() {
        cachingService.putInCache(testChatId, testResponse);
        ListLinksResponse cachedResponse = cachingService.getFromCache(testChatId);
        assertThat(cachedResponse).isNotNull().isEqualTo(testResponse);
        String redisKey = "links:" + testChatId;
        String redisValue = redisTemplate.opsForValue().get(redisKey);
        assertThat(redisValue).isNotNull();
    }

    @Test
    @DisplayName("Should invalidate cache on POST /links")
    void shouldEvictCacheOnAddLink() {
        cachingService.putInCache(testChatId, testResponse);
        assertThat(cachingService.getFromCache(testChatId)).isNotNull();
        cachingService.invalidateCache(testChatId);
        assertThat(cachingService.getFromCache(testChatId)).isNull();
        String redisKey = "links:" + testChatId;
        String redisValue = redisTemplate.opsForValue().get(redisKey);
        assertThat(redisValue).isNull();
    }

    @Test
    @DisplayName("Should invalidate cache on DELETE /links")
    void shouldEvictCacheOnDeleteLink() {
        shouldEvictCacheOnAddLink();
    }

    @Test
    @DisplayName("External eviction is visible on the next read")
    void shouldObserveExternalEviction() {
        cachingService.putInCache(testChatId, testResponse);
        ListLinksResponse initial = cachingService.getFromCache(testChatId);
        assertThat(initial).isNotNull();
        String redisKey = "links:" + testChatId;
        redisTemplate.delete(redisKey);
        assertThat(cachingService.getFromCache(testChatId)).isNull();
    }

    @Test
    @DisplayName("Cache should respect TTL configuration")
    void shouldRespectCacheTTL() {
        cachingService.putInCache(testChatId, testResponse);
        assertThat(cachingService.getFromCache(testChatId)).isNotNull();
        String redisKey = "links:" + testChatId;
        Long ttlSeconds = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        long expectedSeconds = TimeUnit.MILLISECONDS.toSeconds(cacheProperties.getTtl());
        assertThat(ttlSeconds).isNotNull().isGreaterThan(0).isLessThanOrEqualTo(expectedSeconds);
    }
}
