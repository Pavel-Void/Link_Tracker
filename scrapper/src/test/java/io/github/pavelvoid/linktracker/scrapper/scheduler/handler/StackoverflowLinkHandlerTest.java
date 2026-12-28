package io.github.pavelvoid.linktracker.scrapper.scheduler.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientStackoverflowClient;
import io.github.pavelvoid.linktracker.scrapper.client.StackoverflowClient;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StackoverflowLinkHandlerTest {

    @Mock
    ResilientStackoverflowClient stackoverflowClient;

    @Test
    @DisplayName("supports(): распознаёт stackoverflow.com/questions/<id>")
    void supports_stackoverflowQuestionUrl_true() {
        StackoverflowLinkHandler handler = new StackoverflowLinkHandler(stackoverflowClient);

        assertThat(handler.supports("https://stackoverflow.com/questions/12345"))
                .isTrue();
        assertThat(handler.supports("http://stackoverflow.com/questions/12345/some-slug"))
                .isTrue();
    }

    @Test
    @DisplayName("supports(): отклоняет null и невалидные URL")
    void supports_invalid_false() {
        StackoverflowLinkHandler handler = new StackoverflowLinkHandler(stackoverflowClient);

        assertThat(handler.supports(null)).isFalse();
        assertThat(handler.supports("https://stackoverflow.com/questions/abc")).isFalse();
        assertThat(handler.supports("https://example.com/questions/12345")).isFalse();
    }

    @Test
    @DisplayName("check(): невалидный URL -> пусто и нет вызовов клиента")
    void check_invalidUrl_returnsEmptyAndDoesNotCallClient() {
        StackoverflowLinkHandler handler = new StackoverflowLinkHandler(stackoverflowClient);

        List<LinkEvent> events = handler.check("https://example.com/questions/123", Instant.EPOCH);

        assertThat(events).isEmpty();
        verifyNoInteractions(stackoverflowClient);
    }

    @Test
    @DisplayName("check(): формирует события Answer/Comment, фильтрует по sinceExclusive и сортирует")
    void check_filtersAndSortsAndUsesTitle() {
        StackoverflowLinkHandler handler = new StackoverflowLinkHandler(stackoverflowClient);

        String url = "https://stackoverflow.com/questions/12345";
        Instant since = Instant.parse("2020-01-01T00:00:00Z");

        when(stackoverflowClient.getQuestion(eq(12345L), anyString(), anyString()))
                .thenReturn(new StackoverflowClient.StackoverflowQuestionsResponse(
                        List.of(new StackoverflowClient.QuestionItem(12345L, "Question title", null))));

        when(stackoverflowClient.getAnswers(eq(12345L), anyString(), anyString(), eq(1), anyLong()))
                .thenReturn(new StackoverflowClient.StackoverflowAnswersResponse(List.of(
                        new StackoverflowClient.AnswerItem(
                                1L,
                                Instant.parse("2019-12-31T23:59:59Z"),
                                new StackoverflowClient.Owner("oldUser"),
                                "old md",
                                "old body"),
                        new StackoverflowClient.AnswerItem(
                                2L,
                                Instant.parse("2020-01-03T00:00:00Z"),
                                new StackoverflowClient.Owner("newUser"),
                                "  " + "x".repeat(210) + "  ",
                                "fallback"))));

        when(stackoverflowClient.getComments(eq(12345L), anyString(), anyString(), eq(1), anyLong()))
                .thenReturn(new StackoverflowClient.StackoverflowCommentsResponse(
                        List.of(new StackoverflowClient.CommentItem(
                                10L,
                                Instant.parse("2020-01-02T00:00:00Z"),
                                new StackoverflowClient.Owner("cUser"),
                                null,
                                "comment body"))));

        List<LinkEvent> events = handler.check(url, since);

        assertThat(events).hasSize(2);
        assertThat(events.getFirst().type()).isEqualTo("Comment");
        assertThat(events.getFirst().title()).isEqualTo("Question title");
        assertThat(events.get(0).user()).isEqualTo("cUser");
        assertThat(events.get(0).preview()).isEqualTo("comment body");
        assertThat(events.get(1).type()).isEqualTo("Answer");
        assertThat(events.get(1).user()).isEqualTo("newUser");
        assertThat(events.get(1).preview()).hasSize(200);
        assertThat(events.get(1).preview()).doesNotStartWith(" ");
        assertThat(events.get(1).preview()).doesNotEndWith(" ");

        verify(stackoverflowClient).getQuestion(eq(12345L), eq("stackoverflow"), anyString());
        verify(stackoverflowClient).getAnswers(eq(12345L), eq("stackoverflow"), anyString(), eq(1), anyLong());
        verify(stackoverflowClient).getComments(eq(12345L), eq("stackoverflow"), anyString(), eq(1), anyLong());
    }

    @Test
    @DisplayName("check(): sinceExclusive==null -> не падает и использует EPOCH")
    void check_sinceNull_doesNotThrow() {
        StackoverflowLinkHandler handler = new StackoverflowLinkHandler(stackoverflowClient);

        when(stackoverflowClient.getQuestion(anyLong(), anyString(), anyString()))
                .thenReturn(new StackoverflowClient.StackoverflowQuestionsResponse(List.of()));
        when(stackoverflowClient.getAnswers(anyLong(), anyString(), anyString(), eq(1), anyLong()))
                .thenReturn(new StackoverflowClient.StackoverflowAnswersResponse(List.of()));
        when(stackoverflowClient.getComments(anyLong(), anyString(), anyString(), eq(1), anyLong()))
                .thenReturn(new StackoverflowClient.StackoverflowCommentsResponse(List.of()));

        List<LinkEvent> events = handler.check("https://stackoverflow.com/questions/12345", null);

        assertThat(events).isEmpty();
    }

    @Test
    void loadsAdditionalAnswerPages() {
        var client = mock(ResilientStackoverflowClient.class);
        var handler = new StackoverflowLinkHandler(client);
        var item = new StackoverflowClient.AnswerItem(71L, Instant.ofEpochSecond(2), null, "body", null);
        when(client.getAnswers(123L, "stackoverflow", "withbody", 1, 0L))
                .thenReturn(new StackoverflowClient.StackoverflowAnswersResponse(List.of(), true));
        when(client.getAnswers(123L, "stackoverflow", "withbody", 2, 0L))
                .thenReturn(new StackoverflowClient.StackoverflowAnswersResponse(List.of(item)));
        when(client.getComments(123L, "stackoverflow", "withbody", 1, 0L))
                .thenReturn(new StackoverflowClient.StackoverflowCommentsResponse(List.of()));
        assertThat(handler.check("https://stackoverflow.com/questions/123", Instant.EPOCH))
                .extracting(LinkEvent::eventId)
                .containsExactly("stackoverflow:answer:71");
    }
}
