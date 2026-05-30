package backend.academy.linktracker.scrapper.scheduler.sql;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
import backend.academy.linktracker.scrapper.repository.sql.SqlLinkRepository;
import backend.academy.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlLinkUpdateUseCase implements LinkUpdateUseCase {

    private final SqlLinkRepository linkRepo;
    private final SqlSubscriptionRepository subRepo;
    private final ScrapperMetrics metrics;

    public SqlLinkUpdateUseCase(
            SqlLinkRepository linkRepo, SqlSubscriptionRepository subRepo, ScrapperMetrics metrics) {
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
        this.metrics = metrics;
    }

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        long start = System.currentTimeMillis();
        try {
            return linkRepo.findForCheck(limit).stream()
                    .map(l -> new LinkToCheck(l.id(), l.url(), l.lastCheckedAt()))
                    .toList();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    @Override
    public List<Long> findChatIdsByLinkId(long linkId) {
        long start = System.currentTimeMillis();
        try {
            return subRepo.findChatIdsByLinkId(linkId);
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    @Override
    public void updateLastChecked(long linkId, Instant lastCheckedAt) {
        long start = System.currentTimeMillis();
        try {
            linkRepo.updateLastChecked(linkId, lastCheckedAt);
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }
}
