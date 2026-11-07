package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentFilteringProperties;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class UpdateFilter {

    private final List<String> stopWords;
    private final List<String> excludedAuthors;
    private final int minLength;

    public UpdateFilter(AiAgentFilteringProperties properties) {
        this.stopWords = normalize(properties.getStopWords());
        this.excludedAuthors = normalize(properties.getExcludedAuthors());
        this.minLength = properties.getMinLength();
    }

    public boolean shouldKeep(RawLinkUpdate update) {
        if (update == null) {
            return false;
        }
        String text = update.description() == null ? "" : update.description();
        if (text.length() < minLength) {
            return false;
        }
        String author = update.author() == null ? "" : update.author();
        if (excludedAuthors.contains(author.toLowerCase(Locale.ROOT))) {
            return false;
        }
        String lowerText = text.toLowerCase(Locale.ROOT);
        for (String word : stopWords) {
            if (!word.isBlank() && lowerText.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private static List<String> normalize(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(v -> v == null ? "" : v.toLowerCase(Locale.ROOT).trim())
                .filter(v -> !v.isBlank())
                .toList();
    }
}
