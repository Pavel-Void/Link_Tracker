package io.github.pavelvoid.linktracker.scrapper.scheduler.sql;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import io.github.pavelvoid.linktracker.scrapper.scheduler.AbstractLinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlLinkUpdateUseCase extends AbstractLinkUpdateUseCase {

    private final SqlLinkRepository linkRepo;
    private final SqlSubscriptionRepository subRepo;

    public SqlLinkUpdateUseCase(
            SqlLinkRepository linkRepo, SqlSubscriptionRepository subRepo, ScrapperMetrics metrics) {
        super(metrics);
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
    }

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        return recordTime("links", () -> linkRepo.findForCheck(limit).stream()
                .map(l -> new LinkToCheck(l.id(), l.url(), l.lastCheckedAt()))
                .toList());
    }

    @Override
    public List<Long> findChatIdsByLinkId(long linkId) {
        return recordTime("subscriptions", () -> subRepo.findChatIdsByLinkId(linkId));
    }

    @Override
    public void updateLastChecked(long linkId, Instant lastCheckedAt) {
        recordTime(() -> linkRepo.updateLastChecked(linkId, lastCheckedAt));
    }
}
