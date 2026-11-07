package io.github.pavelvoid.linktracker.scrapper.scheduler;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.scheduler.handler.GithubLinkHandler;
import io.github.pavelvoid.linktracker.scrapper.scheduler.handler.LinkHandler;
import io.github.pavelvoid.linktracker.scrapper.scheduler.handler.StackoverflowLinkHandler;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LinkCheckerService {

    private final List<LinkHandler> handlers;
    private final ScrapperMetrics metrics;

    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        if (sinceExclusive == null) sinceExclusive = Instant.EPOCH;

        if (url == null || url.isBlank()) return List.of();

        for (LinkHandler handler : handlers) {
            if (handler.supports(url)) {
                long start = System.currentTimeMillis();
                try {
                    return handler.check(url, sinceExclusive);
                } finally {
                    String scopeType = resolveSource(handler);
                    metrics.recordRequestDuration("external_source", scopeType, System.currentTimeMillis() - start);
                }
            }
        }
        return List.of();
    }

    private String resolveSource(LinkHandler handler) {
        if (handler instanceof GithubLinkHandler) {
            return "github.com";
        }
        if (handler instanceof StackoverflowLinkHandler) {
            return "stackoverflow.com";
        }
        return "unknown";
    }
}
