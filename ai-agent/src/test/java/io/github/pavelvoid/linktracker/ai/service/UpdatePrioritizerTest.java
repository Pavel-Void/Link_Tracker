package io.github.pavelvoid.linktracker.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.ai.properties.AiAgentPrioritizationProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class UpdatePrioritizerTest {

    @Test
    void tc11_highKeyword_shouldReturnHigh() {
        var props = new AiAgentPrioritizationProperties();
        props.setHighKeywords(List.of("critical"));
        props.setLowKeywords(List.of("typo"));

        var prioritizer = new UpdatePrioritizer(props);
        Priority priority = prioritizer.prioritize("critical bug fix");

        assertThat(priority).isEqualTo(Priority.HIGH);
    }

    @Test
    void tc12_noKeywords_shouldReturnMedium() {
        var props = new AiAgentPrioritizationProperties();
        props.setHighKeywords(List.of("critical"));
        props.setLowKeywords(List.of("typo"));

        var prioritizer = new UpdatePrioritizer(props);
        Priority priority = prioritizer.prioritize("regular update");

        assertThat(priority).isEqualTo(Priority.MEDIUM);
    }

    @Test
    void tc13_lowKeyword_shouldReturnLow() {
        var props = new AiAgentPrioritizationProperties();
        props.setHighKeywords(List.of("critical"));
        props.setLowKeywords(List.of("typo"));

        var prioritizer = new UpdatePrioritizer(props);
        Priority priority = prioritizer.prioritize("fix typo in readme");

        assertThat(priority).isEqualTo(Priority.LOW);
    }
}
