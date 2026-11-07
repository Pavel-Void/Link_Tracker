package io.github.pavelvoid.linktracker.scrapper.properties;

import java.time.Duration;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.http.retry")
@Getter
@Setter
@NoArgsConstructor
public class HttpRetryProperties {
    private int maxAttempts = 3;
    private Duration backoff = Duration.ofMillis(500);
    private Set<Integer> retryableStatuses = Set.of(500, 502, 503, 504);
}
