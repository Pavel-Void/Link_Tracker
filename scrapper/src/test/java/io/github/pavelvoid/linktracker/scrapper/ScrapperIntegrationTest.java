package io.github.pavelvoid.linktracker.scrapper;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.wiremock.spring.EnableWireMock;

@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnableWireMock
@TestPropertySource(properties = {"app.rate-limit.limit-for-period=1000", "app.rate-limit.refresh-period=1h"})
class ScrapperIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private io.github.pavelvoid.linktracker.scrapper.client.GithubClient githubClient;

    @MockitoBean
    private io.github.pavelvoid.linktracker.scrapper.client.StackoverflowClient stackoverflowClient;

    @MockitoBean
    private io.github.pavelvoid.linktracker.scrapper.client.BotClient botClient;

    @Test
    @DisplayName("3.1: Регистрация чата → добавление ссылки → получение списка содержит ссылку")
    void test31_addAndGetLink() throws Exception {
        // POST /tg-chat/1 → 200 OK
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        // POST /links → 200 OK
        String addBody = """
            {"link": "https://github.com/user/repo", "tags": ["java"]}
            """;
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://github.com/user/repo"));

        // GET /links → 200 OK, список содержит добавленную ссылку
        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links", hasSize(1)))
                .andExpect(jsonPath("$.links[0].url").value("https://github.com/user/repo"));
    }

    @Test
    @DisplayName("3.2: Регистрация → добавление ссылки → удаление → список пуст")
    void test32_addAndRemoveLink() throws Exception {
        String url = "https://github.com/user/repo";

        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s", "tags": []}
                    """.formatted(url)))
                .andExpect(status().isOk());

        // DELETE /links → 200 OK
        mockMvc.perform(delete("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s"}
                    """.formatted(url)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(url));

        // GET /links → список пуст
        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links", hasSize(0)));
    }

    @Test
    @DisplayName("3.3: Удаление ссылки из несуществующего чата → 4xx, ссылка у существующего чата сохранена")
    void test33_removeLinkFromNonExistentChat() throws Exception {
        String url = "https://github.com/user/repo";

        // Регистрируем чат 1 и добавляем ссылку
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s", "tags": []}
                    """.formatted(url)))
                .andExpect(status().isOk());

        // Пытаемся удалить ссылку от имени несуществующего чата 999 → не 200
        mockMvc.perform(delete("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s"}
                    """.formatted(url)))
                .andExpect(status().is4xxClientError());

        // GET /links для чата 1 → ссылка по-прежнему есть
        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links", hasSize(1)))
                .andExpect(jsonPath("$.links[0].url").value(url));
    }

    @Test
    @DisplayName("3.4: Добавление ссылки в несуществующий чат (chatId=2) → не 200 OK")
    void test34_addLinkToNonExistentChat() throws Exception {
        // Регистрируем только чат 1
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        // Пытаемся добавить ссылку для несуществующего чата 2 → ошибка
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "https://github.com/user/repo", "tags": []}
                    """))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("3.5: Регистрация → удаление чата → попытка добавить ссылку → не 200 OK")
    void test35_addLinkToDeletedChat() throws Exception {
        // Регистрируем чат 1
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        // Удаляем чат 1 → 200 OK
        mockMvc.perform(delete("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        // Пытаемся добавить ссылку в удалённый чат → не 200
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "https://github.com/user/repo", "tags": []}
                    """))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("3.6: Удаление чата, который не был зарегистрирован → 404 Not Found")
    void test36_deleteNonExistentChat() throws Exception {
        mockMvc.perform(delete("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Повторная регистрация уже существующего чата → 4xx Conflict")
    void registerChat_twice_returnsConflict() throws Exception {
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Добавление дублирующей ссылки → 409 Conflict")
    void addLink_duplicate_returnsConflict() throws Exception {
        String url = "https://github.com/user/repo";

        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s", "tags": []}
                    """.formatted(url)))
                .andExpect(status().isOk());

        // Повторное добавление той же ссылки → 409
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "%s", "tags": []}
                    """.formatted(url)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Удаление несуществующей ссылки → 404 Not Found")
    void removeLink_nonExistent_returns404() throws Exception {
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "https://github.com/nobody/repo"}
                    """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Несколько чатов — ссылки изолированы друг от друга")
    void getLinks_multipleChatIds_linksAreIsolated() throws Exception {
        mockMvc.perform(post("/tg-chat/1").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/2").header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "https://github.com/user/repo-a", "tags": []}
                    """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {"link": "https://github.com/user/repo-b", "tags": []}
                    """))
                .andExpect(status().isOk());

        // Чат 1 видит только свою ссылку
        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links", hasSize(1)))
                .andExpect(jsonPath("$.links[0].url").value("https://github.com/user/repo-a"));

        // Чат 2 видит только свою ссылку
        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header("Tg-Chat-Id", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links", hasSize(1)))
                .andExpect(jsonPath("$.links[0].url").value("https://github.com/user/repo-b"));
    }
}
