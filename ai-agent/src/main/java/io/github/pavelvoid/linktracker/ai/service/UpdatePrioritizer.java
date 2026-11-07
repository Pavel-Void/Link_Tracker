package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.properties.AiAgentPrioritizationProperties;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class UpdatePrioritizer {

    private final List<String> highKeywords;
    private final List<String> lowKeywords;

    public UpdatePrioritizer(AiAgentPrioritizationProperties properties) {
        this.highKeywords = normalize(properties.getHighKeywords());
        this.lowKeywords = normalize(properties.getLowKeywords());
    }

    public Priority prioritize(String text) {
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        for (String word : highKeywords) {
            if (!word.isBlank() && lower.contains(word)) {
                return Priority.HIGH;
            }
        }
        for (String word : lowKeywords) {
            if (!word.isBlank() && lower.contains(word)) {
                return Priority.LOW;
            }
        }
        return Priority.MEDIUM;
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
