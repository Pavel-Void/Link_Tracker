package backend.academy.linktracker.scrapper.scheduler;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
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
