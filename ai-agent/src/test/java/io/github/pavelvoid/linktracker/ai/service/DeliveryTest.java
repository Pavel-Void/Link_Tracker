package io.github.pavelvoid.linktracker.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentKafkaProperties;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentSummarizationProperties;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class DeliveryTest {
    @Test
    @SuppressWarnings("unchecked")
    void failedPublicationPropagatesToListener() {
        KafkaTemplate<String, ProcessedLinkUpdate> template = mock(KafkaTemplate.class);
        var properties = new AiAgentKafkaProperties();
        var publisher = new ProcessedUpdatesPublisher(template, properties);
        var update = new ProcessedLinkUpdate(1L, "url", "text", List.of(42L), "LOW", "source:1");
        when(template.send(properties.getProcessedTopic(), "1", update))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
        assertThatThrownBy(() -> publisher.accept(List.of(update)))
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void externalSummarizerRequiresExplicitPublicUrl() {
        var properties = new AiAgentSummarizationProperties();
        properties.setProvider("huggingface");
        properties.setThreshold(1);
        properties.setAllowedUrls(List.of("https://github.com/public/repo"));
        var service = new SummarizationService(properties, _ -> "summary");
        assertThat(service.maybeSummarize("REPORT", "log")).isEqualTo("log");
        assertThat(service.maybeSummarize("https://github.com/private/repo", "private"))
                .isEqualTo("private");
        assertThat(service.maybeSummarize("https://github.com/public/repo", "public"))
                .isEqualTo("summary");
    }

    @Test
    void invalidRecipientsAreRejectedBeforeSummarization() {
        var filter = mock(UpdateFilter.class);
        var update = new RawLinkUpdate(1L, "url", "text", "user", List.of());
        when(filter.shouldKeep(update)).thenReturn(true);
        var summary = mock(SummarizationService.class);
        var processor = new RawUpdateProcessor(filter, summary, mock(UpdatePrioritizer.class));
        assertThatThrownBy(() -> processor.process(update)).isInstanceOf(IllegalArgumentException.class);
        org.mockito.Mockito.verifyNoInteractions(summary);
    }
}
