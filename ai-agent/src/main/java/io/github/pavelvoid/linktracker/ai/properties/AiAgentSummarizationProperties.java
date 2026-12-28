package io.github.pavelvoid.linktracker.ai.properties;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@NoArgsConstructor
@Validated
@ConfigurationProperties(prefix = "ai-agent.summarization")
public class AiAgentSummarizationProperties {

    @Min(0)
    private int threshold = 0;

    private String provider = "stub";

    private java.util.List<String> allowedUrls = java.util.List.of();
}
