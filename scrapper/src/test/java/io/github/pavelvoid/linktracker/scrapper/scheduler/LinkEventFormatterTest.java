package io.github.pavelvoid.linktracker.scrapper.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LinkEventFormatterTest {

    private final LinkEventFormatter formatter = new LinkEventFormatter();

    @Test
    @DisplayName("Форматтер: формирует сообщение с темой, автором и превью (GitHub Issue)")
    void format_githubIssue_containsTitleUserPreview() {
        List<LinkEvent> events = List.of(new LinkEvent(
                "GitHub", "Issue", "Issue title", "alice", Instant.parse("2026-01-01T10:00:00Z"), "preview text"));

        String msg = formatter.format(events);

        assertThat(msg).isNotBlank();
        assertThat(msg).contains("Найдены обновления: 1");
        assertThat(msg).contains("Источник: GitHub");
        assertThat(msg).contains("Тип: Issue");
        assertThat(msg).contains("Тема: Issue title");
        assertThat(msg).contains("Пользователь: alice");
        assertThat(msg).contains("Время: 2026-01-01T10:00:00Z");
        assertThat(msg).contains("Превью: preview text");
    }

    @Test
    @DisplayName("Форматтер: пустые поля заменяются на '-'")
    void format_blankFields_replacedWithDash() {
        List<LinkEvent> events = List.of(new LinkEvent("StackOverflow", "Answer", " ", null, null, ""));

        String msg = formatter.format(events);

        assertThat(msg).contains("Источник: StackOverflow");
        assertThat(msg).contains("Тип: Answer");
        assertThat(msg).contains("Тема: -");
        assertThat(msg).contains("Пользователь: -");
        assertThat(msg).contains("Время: -");
        assertThat(msg).contains("Превью: -");
    }
}
