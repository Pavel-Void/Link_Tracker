package io.github.pavelvoid.linktracker.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentFilteringProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class UpdateFilterTest {

    @Test
    void shouldFilterByStopWords() {
        var props = new AiAgentFilteringProperties();
        props.setStopWords(List.of("spam", "ads"));
        props.setExcludedAuthors(List.of());
        props.setMinLength(0);

        var filter = new UpdateFilter(props);
        var update = new RawLinkUpdate(1L, "url", "this is spam text", "user", List.of(1L));

        assertThat(filter.shouldKeep(update)).isFalse();
    }

    @Test
    void shouldFilterByExcludedAuthor() {
        var props = new AiAgentFilteringProperties();
        props.setStopWords(List.of());
        props.setExcludedAuthors(List.of("bot-user"));
        props.setMinLength(0);

        var filter = new UpdateFilter(props);
        var update = new RawLinkUpdate(2L, "url", "normal text", "bot-user", List.of(1L));

        assertThat(filter.shouldKeep(update)).isFalse();
    }

    @Test
    void shouldFilterByMinLength() {
        var props = new AiAgentFilteringProperties();
        props.setStopWords(List.of());
        props.setExcludedAuthors(List.of());
        props.setMinLength(20);

        var filter = new UpdateFilter(props);
        var update = new RawLinkUpdate(3L, "url", "short text", "user", List.of(1L));

        assertThat(filter.shouldKeep(update)).isFalse();
    }

    @Test
    void shouldPassValidUpdate() {
        var props = new AiAgentFilteringProperties();
        props.setStopWords(List.of("spam"));
        props.setExcludedAuthors(List.of("bot-user"));
        props.setMinLength(5);

        var filter = new UpdateFilter(props);
        var update = new RawLinkUpdate(4L, "url", "valid text", "user", List.of(1L));

        assertThat(filter.shouldKeep(update)).isTrue();
    }
}
