package io.github.pavelvoid.linktracker.bot.metrics;

import io.micrometer.core.instrument.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class BotMetrics {

    private final MeterRegistry registry;

    public BotMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void incCommandRequest(String command) {
        Counter.builder("command_requests_total")
                .tag("command", command)
                .register(registry)
                .increment();
    }

    public void recordCommandDuration(String scope, String scopeType, long millis) {
        Timer.builder("command_duration_ms")
                .tag("scope", scope)
                .tag("scope_type", scopeType)
                .publishPercentileHistogram()
                .serviceLevelObjectives(
                        Duration.ofMillis(50),
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofMillis(500),
                        Duration.ofMillis(1000),
                        Duration.ofMillis(2000))
                .register(registry)
                .record(millis, TimeUnit.MILLISECONDS);
    }

    public void incTelegramRequests() {
        Counter.builder("api_requests_total")
                .tag("source", "telegram")
                .register(registry)
                .increment();
    }

    public void incRejectedNotification() {
        registry.counter("rejected_notification_total").increment();
    }

    public void incSentNotification() {
        Counter.builder("sent_notification_total").register(registry).increment();
    }
}
