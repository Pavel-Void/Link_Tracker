package io.github.pavelvoid.linktracker.ai.dto;

import java.util.List;

public record RawLinkUpdate(Long id, String url, String description, String author, List<Long> tgChatIds) {}
