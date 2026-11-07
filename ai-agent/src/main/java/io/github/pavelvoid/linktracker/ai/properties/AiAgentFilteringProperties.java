package io.github.pavelvoid.linktracker.ai.properties;

import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@NoArgsConstructor
@Validated
@ConfigurationProperties(prefix = "ai-agent.filtering")
public class AiAgentFilteringProperties {

    private List<String> stopWords = List.of();

    private List<String> excludedAuthors = List.of();

    @Min(0)
    private int minLength = 0;
}
