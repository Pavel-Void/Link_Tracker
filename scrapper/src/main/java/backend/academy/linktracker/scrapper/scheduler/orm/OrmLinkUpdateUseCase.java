package backend.academy.linktracker.scrapper.scheduler.orm;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
import backend.academy.linktracker.scrapper.repository.orm.LinkJpaRepository;
import backend.academy.linktracker.scrapper.repository.orm.SubscriptionJpaRepository;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkUpdateUseCase implements LinkUpdateUseCase {

    private final LinkJpaRepository linkRepo;
    private final SubscriptionJpaRepository subRepo;
    private final ScrapperMetrics metrics;

    public OrmLinkUpdateUseCase(
            LinkJpaRepository linkRepo, SubscriptionJpaRepository subRepo, ScrapperMetrics metrics) {
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
        this.metrics = metrics;
    }

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        long start = System.currentTimeMillis();
        try {
            var sort = Sort.by(Sort.Order.asc("lastCheckedAt"), Sort.Order.asc("id"));
            var page = linkRepo.findAll(PageRequest.of(0, limit, sort));

            return page.getContent().stream()
                    .map(l -> new LinkToCheck(l.getId(), l.getUrl(), l.getLastCheckedAt()))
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
            var link = linkRepo.findById(linkId).orElseThrow();
            link.setLastCheckedAt(lastCheckedAt);
            linkRepo.save(link);
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }
}
