package backend.academy.linktracker.scrapper.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange(url = "https://api.stackexchange.com/2.3")
public interface StackoverflowClient {

    @GetExchange("/questions/{id}")
    StackoverflowResponse getQuestion(
            @PathVariable long id,
            @RequestParam String site,
            @RequestParam String key,
            @RequestParam("access_token") String accessToken);

    record StackoverflowItem(
            @JsonProperty("question_id") Long questionId,
            @JsonProperty("last_activity_date") Instant lastActivityDate) {}

    record StackoverflowResponse(List<StackoverflowItem> items) {}
}
