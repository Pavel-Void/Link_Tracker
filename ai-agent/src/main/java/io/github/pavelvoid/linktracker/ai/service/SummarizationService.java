package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.properties.AiAgentSummarizationProperties;
import org.springframework.stereotype.Service;

@Service
public class SummarizationService {

    private final int threshold;
    private final AiAgentSummarizationProperties properties;
    private final Summarizer summarizer;

    public SummarizationService(AiAgentSummarizationProperties properties, Summarizer summarizer) {
        this.properties = properties;
        this.threshold = properties.getThreshold();
        this.summarizer = summarizer;
    }

    public String maybeSummarize(String text) {
        return maybeSummarize(null, text);
    }

    public String maybeSummarize(String url, String text) {
        if ("huggingface".equalsIgnoreCase(properties.getProvider())
                && (url == null
                        || !url.startsWith("https://")
                        || !properties.getAllowedUrls().contains(url))) {
            return text;
        }
        if (text == null) {
            return null;
        }
        if (threshold <= 0 || text.length() <= threshold) {
            return text;
        }
        return summarizer.summarize(text);
    }
}
