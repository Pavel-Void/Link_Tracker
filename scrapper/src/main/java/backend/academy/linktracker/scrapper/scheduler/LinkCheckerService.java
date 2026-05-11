package backend.academy.linktracker.scrapper.scheduler;

import backend.academy.linktracker.scrapper.scheduler.handler.LinkHandler;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LinkCheckerService {

    private final List<LinkHandler> handlers;

    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        if (sinceExclusive == null) sinceExclusive = Instant.EPOCH;

        if (url == null || url.isBlank()) return List.of();

        for (LinkHandler handler : handlers) {
            if (handler.supports(url)) {
                return handler.check(url, sinceExclusive);
            }
        }
        return List.of();
    }
}
