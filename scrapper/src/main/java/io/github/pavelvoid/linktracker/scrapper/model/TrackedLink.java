package io.github.pavelvoid.linktracker.scrapper.model;

import java.time.Instant;
import java.util.List;

public record TrackedLink(Long id, long chatId, String url, List<String> tags, Instant lastChecked) {}
