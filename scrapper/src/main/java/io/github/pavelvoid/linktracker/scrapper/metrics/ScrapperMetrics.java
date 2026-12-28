package io.github.pavelvoid.linktracker.scrapper.metrics;

import io.micrometer.core.instrument.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class ScrapperMetrics {

    private final MeterRegistry registry;

    public ScrapperMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void incApiRequest(String source) {
        Counter.builder("api_requests_total")
                .tag("source", source)
                .register(registry)
                .increment();
    }

    public void recordRequestDuration(String scope, String scopeType, long millis) {
        Timer.builder("request_duration_ms")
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

    private final java.util.concurrent.ConcurrentMap<String, java.util.concurrent.atomic.AtomicLong> active =
            new java.util.concurrent.ConcurrentHashMap<>();

    public void setLinksOnTrack(String domain, long value) {
        active.computeIfAbsent(domain, source -> {
                    var counter = new java.util.concurrent.atomic.AtomicLong();
                    Gauge.builder("links_on_track_total", counter, java.util.concurrent.atomic.AtomicLong::get)
                            .tag("tracked_source", source)
                            .register(registry);
                    return counter;
                })
                .set(value);
    }
}
