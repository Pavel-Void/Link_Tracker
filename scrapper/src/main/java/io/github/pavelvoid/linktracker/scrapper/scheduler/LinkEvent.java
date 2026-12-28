package io.github.pavelvoid.linktracker.scrapper.scheduler;

import java.time.Instant;

public record LinkEvent(
        String source, String type, String title, String user, Instant createdAt, String preview, String eventId) {
    public LinkEvent(String source, String type, String title, String user, Instant createdAt, String preview) {
        this(source, type, title, user, createdAt, preview, null);
    }
}
