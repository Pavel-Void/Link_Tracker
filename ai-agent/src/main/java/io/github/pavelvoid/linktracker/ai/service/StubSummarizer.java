package io.github.pavelvoid.linktracker.ai.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "ai-agent.summarization",
        name = "provider",
        havingValue = "stub",
        matchIfMissing = true)
public class StubSummarizer implements Summarizer {

    private static final int MAX_CHARS = 400;

    @Override
    public String summarize(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        if (text.length() <= MAX_CHARS) {
            return text;
        }
        String trimmed = text.substring(0, MAX_CHARS);
        return trimmed + "...";
    }
}
