package backend.academy.linktracker.ai.service;

import org.springframework.stereotype.Component;

@Component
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
