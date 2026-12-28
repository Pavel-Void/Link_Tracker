package io.github.pavelvoid.linktracker.scrapper.dto;

public record RemoveLinkRequest(
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 512)
        String link) {}
