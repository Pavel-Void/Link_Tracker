package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.client.huggingface.HuggingFaceClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "ai-agent.summarization", name = "provider", havingValue = "huggingface")
public class HuggingFaceSummarizer implements Summarizer {

    private final HuggingFaceClient client;

    public HuggingFaceSummarizer(HuggingFaceClient client) {
        this.client = client;
    }

    @Override
    public String summarize(String text) {
        return client.summarize(text);
    }
}
