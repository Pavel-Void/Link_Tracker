package backend.academy.linktracker.bot;

import backend.academy.linktracker.bot.controller.BotUpdateController;
import com.pengrad.telegrambot.TelegramBot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BotUpdateController.class)
class BotUpdateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TelegramBot telegramBot;

    @Test
    @DisplayName("Тест 1: POST /updates с корректным телом → 200 OK")
    void postUpdates_validBody_returns200() throws Exception {
        String validBody = """
            {
              "id": 1,
              "url": "https://github.com/user/repo",
              "description": "New commit",
              "tgChatIds": [123, 456]
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Тест 1а: POST /updates без description (опциональное поле) → 200 OK")
    void postUpdates_validBodyWithoutDescription_returns200() throws Exception {
        String body = """
            {
              "id": 42,
              "url": "https://stackoverflow.com/questions/12345",
              "tgChatIds": [789]
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Тест 2а: POST /updates без обязательного поля id → не 200 OK")
    void postUpdates_missingId_returns400() throws Exception {
        String body = """
            {
              "url": "https://github.com/user/repo",
              "tgChatIds": [123]
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Тест 2б: POST /updates без обязательного поля url → не 200 OK")
    void postUpdates_missingUrl_returns400() throws Exception {
        String body = """
            {
              "id": 1,
              "tgChatIds": [123]
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Тест 2в: POST /updates с пустым списком tgChatIds → не 200 OK")
    void postUpdates_emptyTgChatIds_returns400() throws Exception {
        String body = """
            {
              "id": 1,
              "url": "https://github.com/user/repo",
              "tgChatIds": []
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Тест 2г: POST /updates без tgChatIds → не 200 OK")
    void postUpdates_missingTgChatIds_returns400() throws Exception {
        String body = """
            {
              "id": 1,
              "url": "https://github.com/user/repo"
            }
            """;

        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Тест 2д: POST /updates с пустым телом → не 200 OK")
    void postUpdates_emptyBody_returns400() throws Exception {
        mockMvc.perform(post("/updates")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
    }
}



