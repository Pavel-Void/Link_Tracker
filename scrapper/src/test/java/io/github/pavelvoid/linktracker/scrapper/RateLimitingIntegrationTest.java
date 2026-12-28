package io.github.pavelvoid.linktracker.scrapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.limit-for-period=2", "app.rate-limit.refresh-period=1h"})
class RateLimitingIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsUntrustedCaller() throws Exception {
        mockMvc.perform(post("/tg-chat/4")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/tg-chat/4").header("X-Service-Token", "wrong")).andExpect(status().isUnauthorized());
    }

    @Test
    void whenLimitExceeded_returnsTooManyRequests() throws Exception {
        var requestWithIp = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("10.0.0.1");
            return request;
        };

        mockMvc.perform(post("/tg-chat/1")
                        .header("X-Service-Token", "test-service-token")
                        .with(requestWithIp))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/2")
                        .header("X-Service-Token", "test-service-token")
                        .with(requestWithIp))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/3")
                        .header("X-Forwarded-For", "192.0.2.3")
                        .header("X-Service-Token", "test-service-token")
                        .with(requestWithIp))
                .andExpect(status().isTooManyRequests());
    }
}
