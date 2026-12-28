package io.github.pavelvoid.linktracker.ai.dto;

import java.util.List;

public record ProcessedLinkUpdate(
        Long id, String url, String description, List<Long> tgChatIds, String priority, String eventId) {
    public ProcessedLinkUpdate(Long id, String url, String description, List<Long> tgChatIds, String priority) {
        this(id, url, description, tgChatIds, priority, null);
    }
}
