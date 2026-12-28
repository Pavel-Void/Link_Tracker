package io.github.pavelvoid.linktracker.bot.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record LinkUpdate(
        @NotNull Long id,
        @NotNull @Size(max = 4096) String url,
        @Size(max = 16384) String description,
        @Size(max = 256) String author,
        @NotNull @NotEmpty @Size(max = 1000) List<@NotNull Long> tgChatIds,
        @Size(max = 32) String priority,
        @Size(max = 256) String eventId) {
    public LinkUpdate(Long id, String url, String description, String author, List<Long> tgChatIds, String priority) {
        this(id, url, description, author, tgChatIds, priority, null);
    }
}
