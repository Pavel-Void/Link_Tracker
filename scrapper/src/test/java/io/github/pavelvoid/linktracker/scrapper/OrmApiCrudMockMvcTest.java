package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.limit-for-period=1000", "app.rate-limit.refresh-period=1h"})
class OrmApiCrudMockMvcTest extends OrmIntegrationTestBase {

    private static final String TG_CHAT_ID = "Tg-Chat-Id";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private SqlLinkRepository pollingRepo;

    @Autowired
    private LinkService linkService;

    @Test
    void resubscribingMakesFailedLinkDueAgain() {
        long chatId = 200L;
        jdbc.sql("insert into chats(id) values (:id)").param("id", chatId).update();
        var request = new AddLinkRequest("https://github.com/user/reopened", List.of());
        long linkId = linkService.addLink(chatId, request).id();
        pollingRepo.postpone(linkId);
        assertThat(pollingRepo.findForCheck(1)).isEmpty();

        linkService.removeLink(chatId, new RemoveLinkRequest(request.link()));
        linkService.addLink(chatId, request);

        assertThat(pollingRepo.findForCheck(1))
                .extracting(SqlLinkRepository.LinkRow::id)
                .containsExactly(linkId);
    }

    @Test
    @DisplayName("[ORM] Регистрация чата -> 200")
    void registerChat_returns200() throws Exception {
        long chatId = 100L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[ORM] Удаление чата -> 200")
    void deleteChat_returns200() throws Exception {
        long chatId = 101L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[ORM] Добавление ссылки в зарегистрированный чат -> 200")
    void addLinkToRegisteredChat_returns200() throws Exception {
        long chatId = 102L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java", "backend"));
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url", is("https://github.com/user/repo")))
                .andExpect(jsonPath("$.tags", containsInAnyOrder("java", "backend")))
                .andExpect(jsonPath("$.id", greaterThan(0)));
    }

    @Test
    @DisplayName("[ORM] Получение списка ссылок в пустом чате -> пустой список")
    void getLinks_empty_returnsEmptyList() throws Exception {
        long chatId = 103L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size", is(0)))
                .andExpect(jsonPath("$.links", hasSize(0)));
    }

    @Test
    @DisplayName("[ORM] Получение списка после добавления -> ссылка присутствует")
    void getLinks_afterAdd_containsLinkWithTags() throws Exception {
        long chatId = 104L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java", "backend"));
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size", is(1)))
                .andExpect(jsonPath("$.links[0].url", is("https://github.com/user/repo")))
                .andExpect(jsonPath("$.links[0].tags", containsInAnyOrder("java", "backend")));
    }

    @Test
    @DisplayName("[ORM] Удаление ссылки из чата -> 200")
    void removeLink_existing_returns200() throws Exception {
        long chatId = 105L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java", "backend"));
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isOk());

        var rm = new RemoveLinkRequest("https://github.com/user/repo");
        mockMvc.perform(delete("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(rm)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url", is("https://github.com/user/repo")));
    }

    @Test
    @DisplayName("[ORM] Список после удаления -> пустой список")
    void getLinks_afterRemove_returnsEmptyList() throws Exception {
        long chatId = 106L;
        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("java", "backend"));
        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isOk());

        var rm = new RemoveLinkRequest("https://github.com/user/repo");
        mockMvc.perform(delete("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(rm)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size", is(0)))
                .andExpect(jsonPath("$.links", hasSize(0)));
    }

    @Test
    @DisplayName("[ORM] Добавление ссылки в незарегистрированный чат -> 404")
    void addLinkToMissingChat_returns404() throws Exception {
        var add = new AddLinkRequest("https://github.com/user/repo", List.of("t1"));

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, 999L)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("[ORM] Повторная регистрация чата -> 409")
    void registerTwice_returns409() throws Exception {
        long chatId = 555L;

        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("[ORM] Повторное добавление той же ссылки -> 409")
    void addSameLinkTwice_returns409() throws Exception {
        long chatId = 777L;

        mockMvc.perform(post("/tg-chat/{id}", chatId).header("X-Service-Token", "test-service-token"))
                .andExpect(status().isOk());

        var add = new AddLinkRequest("https://github.com/user/repo", List.of("t1"));

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/links")
                        .header("X-Service-Token", "test-service-token")
                        .header(TG_CHAT_ID, chatId)
                        .contentType(APPLICATION_JSON)
                        .content(OBJECT_MAPPER.writeValueAsString(add)))
                .andExpect(status().isConflict());
    }
}
