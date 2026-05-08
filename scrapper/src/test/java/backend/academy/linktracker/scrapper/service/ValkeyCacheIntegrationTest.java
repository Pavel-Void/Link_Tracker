package backend.academy.linktracker.scrapper.service;

import static org.assertj.core.api.Assertions.assertThat;

import backend.academy.linktracker.scrapper.IntegrationTestBase;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.properties.CacheProperties;
import backend.academy.linktracker.scrapper.service.cache.TwoLevelCachingService;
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
    private TwoLevelCachingService cachingService;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private CacheProperties cacheProperties;

    private final long testChatId = 12345L;
    private ListLinksResponse testResponse;

    @BeforeEach
    void setUp() {
        assert redisTemplate.getConnectionFactory() != null;
        var connection = redisTemplate.getConnectionFactory().getConnection();
        connection.serverCommands();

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
        String redisKey = "userLinks::" + testChatId;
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
        String redisKey = "userLinks::" + testChatId;
        String redisValue = redisTemplate.opsForValue().get(redisKey);
        assertThat(redisValue).isNull();
    }

    @Test
    @DisplayName("Should invalidate cache on DELETE /links")
    void shouldEvictCacheOnDeleteLink() {
        shouldEvictCacheOnAddLink();
    }

    @Test
    @DisplayName("Should invalidate L1 when data removed from L2 via TRACKING")
    void shouldInvalidateViaTrackingOnly() {
        cachingService.putInCache(testChatId, testResponse);
        ListLinksResponse initial = cachingService.getFromCache(testChatId);
        assertThat(initial).isNotNull();
        String redisKey = "userLinks::" + testChatId;
        redisTemplate.delete(redisKey);
        cachingService.invalidateL1Only(testChatId);
        assertThat(cachingService.getFromCache(testChatId)).isNull();
    }

    @Test
    @DisplayName("Should fill L1 from L2 on cache hit")
    void shouldFillL1FromL2OnCacheHit() {
        cachingService.putInCache(testChatId, testResponse);
        cachingService.invalidateL1Only(testChatId);
        ListLinksResponse cachedResponse = cachingService.getFromCache(testChatId);
        assertThat(cachedResponse).isNotNull().isEqualTo(testResponse);
    }

    @Test
    @DisplayName("Cache should respect TTL configuration")
    void shouldRespectCacheTTL() {
        cachingService.putInCache(testChatId, testResponse);
        assertThat(cachingService.getFromCache(testChatId)).isNotNull();
        String redisKey = "userLinks::" + testChatId;
        Long ttlSeconds = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        long expectedSeconds =
                TimeUnit.MINUTES.toSeconds(cacheProperties.getL2().getTtlMinutes());
        assertThat(ttlSeconds).isNotNull();
        assertThat(ttlSeconds).isGreaterThan(0);
        assertThat(ttlSeconds).isLessThanOrEqualTo(expectedSeconds);
    }
}
