package backend.academy.linktracker.scrapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "app.rate-limit.limit-for-period=2",
    "app.rate-limit.refresh-period=1h"
})
class RateLimitingIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void whenLimitExceeded_returnsTooManyRequests() throws Exception {
        var requestWithIp = (org.springframework.test.web.servlet.request.RequestPostProcessor) request -> {
            request.setRemoteAddr("10.0.0.1");
            return request;
        };

        mockMvc.perform(post("/tg-chat/1").with(requestWithIp))
            .andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/2").with(requestWithIp))
            .andExpect(status().isOk());
        mockMvc.perform(post("/tg-chat/3").with(requestWithIp))
            .andExpect(status().isTooManyRequests());
    }
}
