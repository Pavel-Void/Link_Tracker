package io.github.pavelvoid.linktracker.scrapper.scheduler;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

public abstract class AbstractLinkUpdateUseCase implements LinkUpdateUseCase {

    protected final ScrapperMetrics metrics;
    private final SqlLinkRepository linkRepo;

    protected AbstractLinkUpdateUseCase(SqlLinkRepository linkRepo, ScrapperMetrics metrics) {
        this.linkRepo = linkRepo;
        this.metrics = metrics;
    }

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        return recordTime("links", () -> linkRepo.findForCheck(limit).stream()
                .map(l -> new LinkToCheck(l.id(), l.url(), l.lastCheckedAt()))
                .toList());
    }

    @Override
    public void postpone(long linkId) {
        linkRepo.postpone(linkId);
    }

    @Override
    public void updateLastChecked(long linkId, Instant lastCheckedAt) {
        recordTime(() -> linkRepo.updateLastChecked(linkId, lastCheckedAt));
    }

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
