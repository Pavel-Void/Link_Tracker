package backend.academy.linktracker.scrapper.metrics;

import java.util.List;

public interface TrackedLinksProvider {
    List<String> findAllUrls();
}
