package io.github.pavelvoid.linktracker.scrapper.scheduler;

import java.time.Instant;
import java.util.List;

public interface LinkUpdateUseCase {

    record LinkToCheck(long linkId, String url, Instant lastCheckedAt) {}

    List<LinkToCheck> findLinksToCheck(int limit);

    List<Long> findChatIdsByLinkId(long linkId);

    void postpone(long linkId);

    void updateLastChecked(long linkId, Instant lastCheckedAt);
}
