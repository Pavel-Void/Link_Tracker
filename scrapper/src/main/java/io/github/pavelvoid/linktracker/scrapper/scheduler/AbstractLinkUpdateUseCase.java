package io.github.pavelvoid.linktracker.scrapper.scheduler;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public abstract class AbstractLinkUpdateUseCase implements LinkUpdateUseCase {

    protected final ScrapperMetrics metrics;

    protected <T> T recordTime(String target, Supplier<T> supplier) {
        long start = System.currentTimeMillis();
        try {
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("database", target, System.currentTimeMillis() - start);
        }
    }

    protected void recordTime(Runnable runnable) {
        long start = System.currentTimeMillis();
        try {
            runnable.run();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }
}
