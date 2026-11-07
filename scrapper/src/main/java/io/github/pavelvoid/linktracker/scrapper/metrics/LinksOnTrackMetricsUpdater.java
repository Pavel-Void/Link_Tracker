package io.github.pavelvoid.linktracker.scrapper.metrics;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LinksOnTrackMetricsUpdater {

    private final TrackedLinksProvider linksProvider;
    private final ScrapperMetrics metrics;

    @Scheduled(fixedDelayString = "${app.scheduler.interval:60000}")
    public void update() {
        List<String> urls = linksProvider.findAllUrls();
        Map<String, Long> byDomain = urls.stream()
                .map(this::extractDomain)
                .filter(d -> d != null && !d.isBlank())
                .collect(Collectors.groupingBy(d -> d, Collectors.counting()));

        byDomain.forEach(metrics::setLinksOnTrack);
    }

    private String extractDomain(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost();
        } catch (Exception e) {
            return null;
        }
    }
}
