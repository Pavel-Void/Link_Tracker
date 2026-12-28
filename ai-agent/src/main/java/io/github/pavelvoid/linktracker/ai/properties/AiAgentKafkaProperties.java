package io.github.pavelvoid.linktracker.ai.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@NoArgsConstructor
@Validated
@ConfigurationProperties(prefix = "app.kafka")
public class AiAgentKafkaProperties {

    @NotBlank
    private String rawTopic = "link.raw-updates";

    @NotBlank
    private String rawDlqTopic = "link.raw-updates-dlq";

    @NotBlank
    private String processedTopic = "link.processed-updates";

    @NotBlank
    private String groupId = "ai-agent";

    @Min(1)
    private int partitions = 6;

    @Min(1)
    private short replicationFactor = 3;
}
