package io.github.pavelvoid.linktracker.scrapper.properties;

import java.time.Duration;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
@Getter
@Setter
@NoArgsConstructor
public class RateLimitProperties {
    private int limitForPeriod = 20;
    private Duration refreshPeriod = Duration.ofSeconds(1);
}
