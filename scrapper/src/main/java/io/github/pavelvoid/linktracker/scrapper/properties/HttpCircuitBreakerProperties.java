package io.github.pavelvoid.linktracker.scrapper.properties;

import java.time.Duration;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.http.circuit-breaker")
@Getter
@Setter
@NoArgsConstructor
public class HttpCircuitBreakerProperties {
    private int slidingWindowSize = 10;
    private int minimumRequiredCalls = 5;
    private float failureRateThreshold = 100;
    private int permittedCallsInHalfOpenState = 5;
    private Duration waitDurationInOpenState = Duration.ofSeconds(1);
}
