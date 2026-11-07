package io.github.pavelvoid.linktracker.ai.properties;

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
@ConfigurationProperties(prefix = "ai-agent.prioritization")
public class AiAgentPrioritizationProperties {

    private List<String> highKeywords = List.of();

    private List<String> lowKeywords = List.of();
}
