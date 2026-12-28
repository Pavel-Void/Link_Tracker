package io.github.pavelvoid.linktracker.scrapper.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.kafka.notifications")
@Validated
@Getter
@Setter
@EqualsAndHashCode
@NoArgsConstructor
public class KafkaNotificationProperties {

    @jakarta.validation.constraints.AssertTrue(message = "Use JSON or direct Avro with APP_KAFKA_TOPIC=link-updates")
    public boolean isValidRoute() {
        return "json".equals(serializationFormat)
                || ("avro".equals(serializationFormat) && "link-updates".equals(topic));
    }

    @NotBlank
    private String topic = "link-updates";

    @Min(1)
    private int partitions = 6;

    @Min(1)
    private short replicationFactor = 3;

    @NotBlank
    private String serializationFormat = "json";

    @NotBlank
    private String schemaRegistryUrl = "http://localhost:8086";
}
