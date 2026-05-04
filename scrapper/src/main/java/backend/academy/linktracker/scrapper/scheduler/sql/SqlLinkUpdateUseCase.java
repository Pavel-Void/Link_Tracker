package backend.academy.linktracker.scrapper.scheduler.sql;

import backend.academy.linktracker.scrapper.repository.sql.SqlLinkRepository;
import backend.academy.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlLinkUpdateUseCase implements LinkUpdateUseCase {

    private final SqlLinkRepository linkRepo;
    private final SqlSubscriptionRepository subRepo;

    @Override
    public List<LinkToCheck> findLinksToCheck(int limit) {
        return linkRepo.findForCheck(limit).stream()
                .map(l -> new LinkToCheck(l.id(), l.url(), l.lastCheckedAt()))
                .toList();
    }

    @Override
    public List<Long> findChatIdsByLinkId(long linkId) {
        return subRepo.findChatIdsByLinkId(linkId);
    }

    @Override
    public void updateLastChecked(long linkId, Instant lastCheckedAt) {
        linkRepo.updateLastChecked(linkId, lastCheckedAt);
    }
}
