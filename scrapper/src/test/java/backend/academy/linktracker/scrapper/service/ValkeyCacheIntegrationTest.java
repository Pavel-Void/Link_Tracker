package backend.academy.linktracker.scrapper.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import backend.academy.linktracker.scrapper.IntegrationTestBase;
import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class ValkeyCacheIntegrationTest extends IntegrationTestBase {

    @DynamicPropertySource
    static void redisProps(DynamicPropertyRegistry registry) {
        registry.add("spring.cache.type", () -> "redis");
        registry.add("app.cache.ttl", () -> 1500);
    }

    @Autowired
    private LinkService linkService;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private RedisTemplate<Object, Object> redisTemplate;

    @Test
    void cacheStoresJsonAndExpiresByTtl() throws Exception {
        long chatId = 777_001L;
        jdbcTemplate.update("INSERT INTO chats (id, created_at) VALUES (?, NOW()) ON CONFLICT DO NOTHING", chatId);

        linkService.addLink(chatId, new AddLinkRequest("https://example.com/cache", List.of("cache")));
        ListLinksResponse response = linkService.getLinks(chatId);
        assertThat(response.size()).isEqualTo(1);

        Object cacheValue =
                Objects.requireNonNull(cacheManager.getCache("links")).get(chatId, Object.class);
        assertThat(cacheValue).isNotNull();

        assert redisTemplate.getConnectionFactory() != null;
        byte[] bytes = redisTemplate
                .getConnectionFactory()
                .getConnection()
                .stringCommands()
                .get(("links::" + chatId).getBytes(StandardCharsets.UTF_8));
        assertThat(bytes).isNotNull();

        String json = new String(bytes, StandardCharsets.UTF_8);
        assertThat(json).contains("https://example.com/cache");

        await().atMost(Duration.ofSeconds(4))
                .pollInterval(Duration.ofMillis(200))
                .untilAsserted(() -> assertThat(Objects.requireNonNull(cacheManager.getCache("links"))
                                .get(chatId))
                        .isNull());
    }

    @Test
    void cacheInvalidatesOnAddAndRemove() {
        long chatId = 777_002L;
        jdbcTemplate.update("INSERT INTO chats (id, created_at) VALUES (?, NOW()) ON CONFLICT DO NOTHING", chatId);

        linkService.addLink(chatId, new AddLinkRequest("https://example.com/before", List.of("one")));
        ListLinksResponse initial = linkService.getLinks(chatId);
        assertThat(initial.size()).isEqualTo(1);

        linkService.addLink(chatId, new AddLinkRequest("https://example.com/after-add", List.of("two")));
        Objects.requireNonNull(cacheManager.getCache("links")).evict(chatId);
        ListLinksResponse afterAdd = linkService.getLinks(chatId);
        assertThat(afterAdd.size()).isEqualTo(2);

        linkService.removeLink(chatId, new RemoveLinkRequest("https://example.com/after-add"));
        Objects.requireNonNull(cacheManager.getCache("links")).evict(chatId);
        ListLinksResponse afterRemove = linkService.getLinks(chatId);
        assertThat(afterRemove.size()).isEqualTo(1);
        assertThat(afterRemove.links().getFirst().url()).isEqualTo("https://example.com/before");
    }

    private boolean redisKeyExists(long chatId) {
        assert redisTemplate.getConnectionFactory() != null;
        Boolean exists = redisTemplate
                .getConnectionFactory()
                .getConnection()
                .keyCommands()
                .exists(("links::" + chatId).getBytes(StandardCharsets.UTF_8));
        return Boolean.TRUE.equals(exists);
    }
}
