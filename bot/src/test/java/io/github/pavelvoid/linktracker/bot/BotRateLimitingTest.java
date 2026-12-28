package io.github.pavelvoid.linktracker.bot;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.pavelvoid.linktracker.bot.service.LinkUpdateNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "app.kafka.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.rate-limit.limit-for-period=2", "app.rate-limit.refresh-period=1h"})
class BotRateLimitingTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LinkUpdateNotificationService notificationService;

    @Test
    void rejectsMissingToken() throws Exception {
        mockMvc.perform(post("/updates")).andExpect(status().isUnauthorized());
    }

    @Test
    void whenLimitExceeded_returnsTooManyRequests() throws Exception {
        String body = """
            {
              "id": 1,
              "url": "https://github.com/user/repo",
              "description": "Update",
              "tgChatIds": [1]
            }
            """;

        var requestWithIp = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("10.0.0.1");
            return request;
        };

        mockMvc.perform(post("/updates")
                        .header("X-Service-Token", "test-service")
                        .with(requestWithIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/updates")
                        .header("X-Service-Token", "test-service")
                        .with(requestWithIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/updates")
                        .header("X-Service-Token", "test-service")
                        .header("X-Forwarded-For", "192.0.2.1")
                        .with(requestWithIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests());
    }
}
