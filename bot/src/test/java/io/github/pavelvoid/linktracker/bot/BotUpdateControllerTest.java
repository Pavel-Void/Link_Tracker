package io.github.pavelvoid.linktracker.bot;

import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.pavelvoid.linktracker.bot.controller.BotUpdateController;
import io.github.pavelvoid.linktracker.bot.service.LinkUpdateNotificationService;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

@WebMvcTest(controllers = BotUpdateController.class, properties = "app.notifications.transport=http")
class BotUpdateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LinkUpdateNotificationService notificationService;

    @ParameterizedTest(name = "{index}: ожидаем {1}")
    @MethodSource("postUpdatesCases")
    @DisplayName("POST /updates: параметризованные проверки тела → статус ответа")
    void postUpdates_body_returnsExpectedStatus(String body, ResultMatcher expectedStatus) throws Exception {
        mockMvc.perform(post("/updates").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(expectedStatus);
    }

    static Stream<Arguments> postUpdatesCases() {
        return Stream.of(
                // корректное тело → 200
                arguments("""
                        {
                          "id": 1,
                          "url": "https://github.com/user/repo",
                          "description": "New commit",
                          "tgChatIds": [123, 456]
                        }
                        """, status().isOk()),

                // без description (опционально) → 200
                arguments("""
                        {
                          "id": 42,
                          "url": "https://stackoverflow.com/questions/12345",
                          "tgChatIds": [789]
                        }
                        """, status().isOk()),

                // без id → 400
                arguments("""
                        {
                          "url": "https://github.com/user/repo",
                          "tgChatIds": [123]
                        }
                        """, status().isBadRequest()),

                // без url → 400
                arguments("""
                        {
                          "id": 1,
                          "tgChatIds": [123]
                        }
                        """, status().isBadRequest()),

                // tgChatIds пустой → 400
                arguments("""
                        {
                          "id": 1,
                          "url": "https://github.com/user/repo",
                          "tgChatIds": []
                        }
                        """, status().isBadRequest()),

                // без tgChatIds → 400
                arguments("""
                        {
                          "id": 1,
                          "url": "https://github.com/user/repo"
                        }
                        """, status().isBadRequest()),

                // пустое тело → 400
                arguments("{}", status().isBadRequest()));
    }
}
