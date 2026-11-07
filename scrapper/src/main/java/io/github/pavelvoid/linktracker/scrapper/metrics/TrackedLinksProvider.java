package io.github.pavelvoid.linktracker.scrapper.metrics;

import java.util.List;

public interface TrackedLinksProvider {
    List<String> findAllUrls();
}
