package io.github.pavelvoid.linktracker.scrapper.properties;

import jakarta.validation.constraints.Min;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.kafka.outbox")
@Validated
@Getter
@Setter
@EqualsAndHashCode
@NoArgsConstructor
public class OutboxProperties {

    @Min(1)
    private int batchSize = 100;

    @Min(100)
    private long pollIntervalMs = 1000L;

    @Min(1)
    private int maxAttempts = 5;

    @Min(100)
    private long retryBackoffMs = 1000L;

    @Min(30)
    private long requeueInProgressAfterSeconds = 300L;
}
