package io.github.pavelvoid.linktracker.scrapper.metrics;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LinksOnTrackMetricsUpdater {

    private final io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository links;
    private final ScrapperMetrics metrics;

    @Scheduled(fixedDelayString = "${app.scheduler.interval:60000}")
    public void update() {
        var counts = links.countActiveBySource();
        for (String source : List.of("github.com", "stackoverflow.com", "other")) {
            metrics.setLinksOnTrack(source, counts.getOrDefault(source, 0L));
        }
    }
}
