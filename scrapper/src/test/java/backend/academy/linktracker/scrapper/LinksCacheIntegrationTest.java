package backend.academy.linktracker.scrapper;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class LinksCacheIntegrationTest extends IntegrationTestBase {

    private static final String TG_CHAT_ID = "Tg-Chat-Id";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RedisTemplate<String, String> redisTemplate;

    @Test
    @DisplayName("Первый запрос GET /list заполняет кэш")
    void getList_firstCall_populatesCache() throws Exception {
        long chatId = 200L;
        mockMvc.perform(post("/tg-chat/{id}", chatId)).andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java"));
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add)))
            .andExpect(status().isOk());

        String cacheKeyAfterAdd = "links:" + chatId;
        String valueAfterAdd = redisTemplate.opsForValue().get(cacheKeyAfterAdd);
        assertThat(valueAfterAdd).isNull();

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size", is(1)));

        String cachedValue = redisTemplate.opsForValue().get(cacheKeyAfterAdd);
        assertThat(cachedValue).isNotNull().contains("github.com/user/repo");
    }

    @Test
    @DisplayName("Второй запрос GET /list возвращает данные из кэша")
    void getList_secondCall_returnsFromCache() throws Exception {
        long chatId = 201L;
        mockMvc.perform(post("/tg-chat/{id}", chatId)).andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java"));
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId))
            .andExpect(status().isOk());

        String cacheKey = "links:" + chatId;
        String firstCacheValue = redisTemplate.opsForValue().get(cacheKey);

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size", is(1)))
            .andExpect(jsonPath("$.links[0].url", is("https://github.com/user/repo")));

        String secondCacheValue = redisTemplate.opsForValue().get(cacheKey);
        assertThat(secondCacheValue).isEqualTo(firstCacheValue);
    }

    @Test
    @DisplayName("Добавление ссылки инвалидирует кэш")
    void addLink_invalidatesCache() throws Exception {
        long chatId = 202L;
        mockMvc.perform(post("/tg-chat/{id}", chatId)).andExpect(status().isOk());

        var add1 = new AddLinkRequest("https://github.com/user/repo1", List.of("java"));
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add1)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId)).andExpect(status().isOk());

        String cacheKey = "links:" + chatId;
        String cachedValueBefore = redisTemplate.opsForValue().get(cacheKey);
        assertThat(cachedValueBefore).isNotNull();

        var add2 = new AddLinkRequest("https://github.com/user/repo2", List.of("spring"));
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add2)))
            .andExpect(status().isOk());

        String cachedValueAfter = redisTemplate.opsForValue().get(cacheKey);
        assertThat(cachedValueAfter).isNull();
    }

    @Test
    @DisplayName("Удаление ссылки инвалидирует кэш")
    void removeLink_invalidatesCache() throws Exception {
        long chatId = 203L;
        mockMvc.perform(post("/tg-chat/{id}", chatId)).andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java"));
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size", is(1)));

        String cacheKey = "links:" + chatId;
        String cachedValueBefore = redisTemplate.opsForValue().get(cacheKey);
        assertThat(cachedValueBefore).isNotNull();

        var rm = new RemoveLinkRequest("https://github.com/user/repo");
        mockMvc.perform(delete("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(rm)))
            .andExpect(status().isOk());

        String cachedValueAfter = redisTemplate.opsForValue().get(cacheKey);
        assertThat(cachedValueAfter).isNull();

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size", is(0)));
    }

    @Test
    @DisplayName("Кэш имеет правильный TTL")
    void cache_hasCorrectTTL() throws Exception {
        long chatId = 204L;
        mockMvc.perform(post("/tg-chat/{id}", chatId)).andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of());
        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId)).andExpect(status().isOk());

        String cacheKey = "links:" + chatId;

        Long ttl = redisTemplate.getExpire(cacheKey, TimeUnit.MILLISECONDS);
        assertThat(ttl)
            .isGreaterThan(0)
            .isLessThanOrEqualTo(60000); // Тест конфиг имеет TTL 60 сек
    }

    @Test
    @DisplayName("Разные чаты имеют отдельные кэши")
    void differentChats_haveSeparateCaches() throws Exception {
        long chatId1 = 205L;
        long chatId2 = 206L;

        mockMvc.perform(post("/tg-chat/{id}", chatId1)).andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/{id}", chatId2)).andExpect(status().isOk());

        var add1 = new AddLinkRequest("https://github.com/user/repo1", List.of());
        var add2 = new AddLinkRequest("https://github.com/user/repo2", List.of());

        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId1)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add1)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                .header(TG_CHAT_ID, chatId2)
                .contentType(APPLICATION_JSON)
                .content(OBJECT_MAPPER.writeValueAsString(add2)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.links[0].url", is("https://github.com/user/repo1")));

        mockMvc.perform(get("/links").header(TG_CHAT_ID, chatId2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.links[0].url", is("https://github.com/user/repo2")));

        String cache1 = redisTemplate.opsForValue().get("links:" + chatId1);
        String cache2 = redisTemplate.opsForValue().get("links:" + chatId2);

        assertThat(cache1).contains("repo1").doesNotContain("repo2");
        assertThat(cache2).contains("repo2").doesNotContain("repo1");
    }
}
