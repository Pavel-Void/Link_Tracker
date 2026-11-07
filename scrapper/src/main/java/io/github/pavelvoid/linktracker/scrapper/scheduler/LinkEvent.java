package io.github.pavelvoid.linktracker.scrapper.scheduler;

import java.time.Instant;

public record LinkEvent(String source, String type, String title, String user, Instant createdAt, String preview) {}
