package io.github.pavelvoid.linktracker.bot.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.kafka")
@Validated
@Getter
@Setter
@EqualsAndHashCode
@NoArgsConstructor
public class BotKafkaProperties {

    @NotBlank
    private String topic = "link-updates";

    @NotBlank
    private String dlqTopic = "link-updates-dlq";

    @NotBlank
    private String groupId = "bot-notifications";

    @Min(1)
    private int maxAttempts = 3;

    @Min(0)
    private long retryBackoffMs = 1000L;

    @Min(1)
    private int partitions = 6;

    @Min(1)
    private short replicationFactor = 1;

    @NotBlank
    private String serializationFormat = "json";

    @NotBlank
    private String schemaRegistryUrl = "http://localhost:8086";
}
