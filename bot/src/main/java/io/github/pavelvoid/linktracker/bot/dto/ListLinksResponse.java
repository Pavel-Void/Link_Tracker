package io.github.pavelvoid.linktracker.bot.dto;

import java.util.List;

public record ListLinksResponse(List<LinkResponse> links, Integer size, Long nextAfter) {

    public ListLinksResponse(List<LinkResponse> links, Integer size) {
        this(links, size, null);
    }
}
