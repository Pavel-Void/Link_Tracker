package io.github.pavelvoid.linktracker.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.ai.properties.AiAgentSummarizationProperties;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class SummarizationServiceTest {

    @Test
    void shouldSummarizeLongText() {
        var props = new AiAgentSummarizationProperties();
        props.setThreshold(10);

        var called = new AtomicBoolean(false);
        Summarizer summarizer = _ -> {
            called.set(true);
            return "summary";
        };

        var service = new SummarizationService(props, summarizer);
        String result = service.maybeSummarize("this text is definitely longer than threshold");

        assertThat(called.get()).isTrue();
        assertThat(result).isEqualTo("summary");
    }

    @Test
    void shouldReturnShortTextAsIs() {
        var props = new AiAgentSummarizationProperties();
        props.setThreshold(100);

        var called = new AtomicBoolean(false);
        Summarizer summarizer = _ -> {
            called.set(true);
            return "summary";
        };

        var service = new SummarizationService(props, summarizer);
        String result = service.maybeSummarize("short");

        assertThat(called.get()).isFalse();
        assertThat(result).isEqualTo("short");
    }
}
