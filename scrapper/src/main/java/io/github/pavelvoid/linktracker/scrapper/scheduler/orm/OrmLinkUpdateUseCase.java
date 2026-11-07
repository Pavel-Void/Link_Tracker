package io.github.pavelvoid.linktracker.scrapper.scheduler.orm;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.LinkJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.SubscriptionJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.scheduler.AbstractLinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkUpdateUseCase extends AbstractLinkUpdateUseCase {

    private final LinkJpaRepository linkRepo;
    private final SubscriptionJpaRepository subRepo;

    public OrmLinkUpdateUseCase(
            LinkJpaRepository linkRepo, SubscriptionJpaRepository subRepo, ScrapperMetrics metrics) {
        super(metrics);
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
    }

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        return recordTime("links", () -> {
            var sort = Sort.by(Sort.Order.asc("lastCheckedAt"), Sort.Order.asc("id"));
            var page = linkRepo.findAll(PageRequest.of(0, limit, sort));

            return page.getContent().stream()
                    .map(l -> new LinkToCheck(l.getId(), l.getUrl(), l.getLastCheckedAt()))
                    .toList();
        });
    }

    @Override
    public List<Long> findChatIdsByLinkId(long linkId) {
        return recordTime("subscriptions", () -> subRepo.findChatIdsByLinkId(linkId));
    }

    @Override
    public void updateLastChecked(long linkId, Instant lastCheckedAt) {
        recordTime(() -> {
            var link = linkRepo.findById(linkId).orElseThrow();
            link.setLastCheckedAt(lastCheckedAt);
            linkRepo.save(link);
        });
    }
}
