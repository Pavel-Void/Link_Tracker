package io.github.pavelvoid.linktracker.scrapper.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AddLinkRequest(
        @NotBlank
        @Size(max = 512)
        @Pattern(
                regexp =
                        "https://(?:github\\.com/[A-Za-z0-9][A-Za-z0-9-]{0,38}/(?!\\.{1,2}$)[A-Za-z0-9_.-]{1,100}|stackoverflow\\.com/questions/[1-9][0-9]{0,17})")
        String link,

        @Size(max = 20) List<@NotBlank @Size(max = 64) String> tags) {
    public AddLinkRequest {
        if (link != null) {
            link = link.strip().replaceFirst("^http://", "https://").replaceFirst("/$", "");
            link = link.replaceFirst(
                    "^https://stackoverflow\\.com/(?:q|questions)/([0-9]{1,18})(?:/[a-zA-Z0-9_-]+)?$",
                    "https://stackoverflow.com/questions/$1");
        }
    }
}
