package io.github.pavelvoid.linktracker.scrapper.dto;

import java.util.List;

public record AddLinkRequest(String link, List<String> tags) {}
