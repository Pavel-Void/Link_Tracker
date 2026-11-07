package io.github.pavelvoid.linktracker.scrapper.scheduler.handler;

import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
import java.util.List;

public interface LinkHandler {

    boolean supports(String url);

    List<LinkEvent> check(String url, Instant sinceExclusive);

    static String preview200(String s) {
        if (s == null) return null;
        String trimmed = s.strip();
        if (trimmed.length() <= 200) return trimmed;
        return trimmed.substring(0, 200);
    }
}
