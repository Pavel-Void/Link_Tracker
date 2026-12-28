package io.github.pavelvoid.linktracker.ai.client.huggingface;

import io.github.pavelvoid.linktracker.ai.properties.HuggingFaceProperties;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "ai-agent.summarization", name = "provider", havingValue = "huggingface")
public class HuggingFaceClient {

    private final RestClient restClient;
    private final HuggingFaceProperties properties;

    public HuggingFaceClient(RestClient.Builder restClientBuilder, HuggingFaceProperties properties) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(3000);
        this.restClient = restClientBuilder
                .requestFactory(factory)
                .baseUrl(properties.getBaseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getToken())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.properties = properties;
    }

    public String summarize(String text) {
        if (properties.getToken() == null
                || properties.getToken().isBlank()
                || properties.getToken().contains("{")) {
            log.atWarn().log("Hugging Face token is missing or invalid, skipping summarization");
            return text;
        }

        String prompt = text.substring(0, Math.min(2000, text.length()))
                .replaceAll("(?m)^Пользователь:.*$", "")
                .replaceAll("https?://\\S+", "[URL]");

        HuggingFaceRequest request = new HuggingFaceRequest(
                prompt,
                new HuggingFaceRequest.Parameters(
                        properties.getMaxLength(), properties.getMinLength(), properties.isDoSample()));

        try {
            @SuppressWarnings("unchecked")
            List<java.util.Map<String, Object>> response = restClient
                    .post()
                    .uri("/models/" + properties.getModel())
                    .body(request)
                    .retrieve()
                    .body(List.class);

            if (response == null || response.isEmpty()) {
                return text;
            }

            Object summary = response.getFirst().get("summary_text");
            return summary == null ? text : summary.toString();
        } catch (Exception e) {
            log.warn(
                    "Hugging Face unavailable ({}), using original text",
                    e.getClass().getSimpleName());
            return text;
        }
    }
}
