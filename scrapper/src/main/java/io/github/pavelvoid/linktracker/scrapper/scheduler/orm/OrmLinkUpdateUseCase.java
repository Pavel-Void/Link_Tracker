package io.github.pavelvoid.linktracker.scrapper.scheduler.orm;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.SubscriptionJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.scheduler.AbstractLinkUpdateUseCase;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkUpdateUseCase extends AbstractLinkUpdateUseCase {

    private final SubscriptionJpaRepository subRepo;

    public OrmLinkUpdateUseCase(
            SqlLinkRepository linkRepo, SubscriptionJpaRepository subRepo, ScrapperMetrics metrics) {
        super(linkRepo, metrics);
        this.subRepo = subRepo;
    }

    @Override
    public List<Long> findChatIdsByLinkId(long linkId) {
        return recordTime("subscriptions", () -> subRepo.findChatIdsByLinkId(linkId));
    }
}
