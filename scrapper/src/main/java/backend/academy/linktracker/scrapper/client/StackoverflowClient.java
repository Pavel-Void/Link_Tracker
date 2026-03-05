package backend.academy.linktracker.scrapper.client;

import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class StackoverflowClient {

    private static final String BASE_URL = "https://api.stackexchange.com/2.3";
    private final RestClient restClient;
    private final StackoverflowProperties properties;

    public StackoverflowClient(StackoverflowProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
            .baseUrl(BASE_URL)
            .build();
    }

    public Instant getQuestionLastUpdated(long questionId) {
        log.atInfo()
            .addKeyValue("event", "stackoverflow_check")
            .addKeyValue("questionId", questionId)
            .log("Проверка обновлений StackOverflow вопроса");
        StackoverflowResponse response = restClient.get()
            .uri(uriBuilder -> uriBuilder
                .path("/questions/{id}")
                .queryParam("site", "stackoverflow")
                .queryParam("key", properties.getKey())
                .queryParam("access_token", properties.getAccessToken())
                .build(questionId))
            .retrieve()
            .body(StackoverflowResponse.class);
        if (response != null && response.items() != null && !response.items().isEmpty()) {
            return response.items().getFirst().lastActivityDate();
        }
        return null;
    }

    public record StackoverflowItem(
        @com.fasterxml.jackson.annotation.JsonProperty("question_id") Long questionId,
        @com.fasterxml.jackson.annotation.JsonProperty("last_activity_date") Instant lastActivityDate) {}

    public record StackoverflowResponse(List<StackoverflowItem> items) {}
}
