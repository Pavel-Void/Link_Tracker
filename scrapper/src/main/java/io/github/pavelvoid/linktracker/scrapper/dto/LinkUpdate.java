package io.github.pavelvoid.linktracker.scrapper.dto;

import java.util.List;

public record LinkUpdate(Long id, String url, String description, String author, List<Long> tgChatIds, String eventId) {
    public LinkUpdate(Long id, String url, String description, String author, List<Long> tgChatIds) {
        this(id, url, description, author, tgChatIds, null);
    }
}
