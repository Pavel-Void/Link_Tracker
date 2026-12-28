package io.github.pavelvoid.linktracker.scrapper.scheduler.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.github.pavelvoid.linktracker.scrapper.client.GithubClient;
import io.github.pavelvoid.linktracker.scrapper.client.ResilientGithubClient;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GithubLinkHandlerTest {

    @Mock
    ResilientGithubClient githubClient;

    @Test
    @DisplayName("supports(): распознаёт github.com/owner/repo")
    void supports_githubRepoUrl_true() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);

        assertThat(handler.supports("https://github.com/owner/repo")).isTrue();
        assertThat(handler.supports("http://github.com/owner/repo")).isTrue();
        assertThat(handler.supports("https://github.com/owner/repo/issues")).isTrue();
    }

    @Test
    @DisplayName("supports(): отклоняет null и невалидные URL")
    void supports_invalid_false() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);

        assertThat(handler.supports(null)).isFalse();
        assertThat(handler.supports("https://example.com/owner/repo")).isFalse();
        assertThat(handler.supports("https://github.com/owner")).isFalse();
    }

    @Test
    @DisplayName("check(): невалидный URL -> пусто и нет вызовов клиента")
    void check_invalidUrl_returnsEmptyAndDoesNotCallClient() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);

        List<LinkEvent> events = handler.check("https://example.com/owner/repo", Instant.EPOCH);

        assertThat(events).isEmpty();
        verifyNoInteractions(githubClient);
    }

    @Test
    @DisplayName("check(): sinceExclusive==null -> в getIssues уходит Instant.EPOCH")
    void check_sinceNull_passesEpochToIssues() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);
        when(githubClient.getIssues(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(List.of());
        when(githubClient.getPulls(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(List.of());

        handler.check("https://github.com/owner/repo", null);

        ArgumentCaptor<String> sinceCaptor = ArgumentCaptor.forClass(String.class);
        verify(githubClient).getIssues(eq("owner"), eq("repo"), eq("all"), sinceCaptor.capture());
        assertThat(sinceCaptor.getValue()).isEqualTo(Instant.EPOCH.toString());
    }

    @Test
    @DisplayName("check(): фильтрует issue с pull_request и createdAt <= sinceExclusive")
    void check_filtersIssuesCorrectly() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);
        Instant since = Instant.parse("2020-01-01T00:00:00Z");

        GithubClient.GithubIssueResponse isPr = new GithubClient.GithubIssueResponse(
                1L,
                "pr-as-issue",
                "body",
                Instant.parse("2020-01-02T00:00:00Z"),
                new GithubClient.GithubUser("alice"),
                new Object());
        GithubClient.GithubIssueResponse oldIssue = new GithubClient.GithubIssueResponse(
                2L, "old", "body", Instant.parse("2019-12-31T23:59:59Z"), new GithubClient.GithubUser("bob"), null);
        GithubClient.GithubIssueResponse newIssue = new GithubClient.GithubIssueResponse(
                3L,
                "new",
                "  " + "x".repeat(210) + "  ",
                Instant.parse("2020-01-03T00:00:00Z"),
                new GithubClient.GithubUser("carol"),
                null);

        when(githubClient.getIssues(eq("owner"), eq("repo"), eq("all"), anyString()))
                .thenReturn(List.of(isPr, oldIssue, newIssue));
        when(githubClient.getPulls(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(List.of());

        List<LinkEvent> events = handler.check("https://github.com/owner/repo", since);

        assertThat(events).hasSize(1);
        LinkEvent e = events.getFirst();
        assertThat(e.type()).isEqualTo("Issue");
        assertThat(e.title()).isEqualTo("new");
        assertThat(e.user()).isEqualTo("carol");
        assertThat(e.createdAt()).isEqualTo(Instant.parse("2020-01-03T00:00:00Z"));
        assertThat(e.preview()).hasSize(200);
        assertThat(e.preview()).doesNotStartWith(" ");
        assertThat(e.preview()).doesNotEndWith(" ");
    }

    @Test
    @DisplayName("check(): pulls идут по created desc и при первом createdAt <= sinceExclusive делается break")
    void check_pullsBreakOnOldestSince_ListAfterOldNotProcessed() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);
        Instant since = Instant.parse("2020-01-10T00:00:00Z");

        GithubClient.GithubPullResponse newPr = new GithubClient.GithubPullResponse(
                1L, "new", "body", Instant.parse("2020-01-12T00:00:00Z"), new GithubClient.GithubUser("alice"));
        GithubClient.GithubPullResponse oldPr = new GithubClient.GithubPullResponse(
                2L, "old", "body", Instant.parse("2020-01-09T00:00:00Z"), new GithubClient.GithubUser("bob"));
        GithubClient.GithubPullResponse shouldNotBeProcessed = new GithubClient.GithubPullResponse(
                3L, "very old", "body", Instant.parse("2019-12-01T00:00:00Z"), new GithubClient.GithubUser("carol"));

        when(githubClient.getIssues(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(List.of());
        when(githubClient.getPulls("owner", "repo", "all", "created", "desc", since))
                .thenReturn(List.of(newPr, oldPr, shouldNotBeProcessed));

        List<LinkEvent> events = handler.check("https://github.com/owner/repo", since);

        assertThat(events).hasSize(1);
        assertThat(events.getFirst().type()).isEqualTo("Pull Request");
        assertThat(events.getFirst().title()).isEqualTo("new");
    }

    @Test
    @DisplayName("check(): итоговые события сортируются по createdAt по возрастанию")
    void check_eventsSortedByCreatedAtAsc() {
        GithubLinkHandler handler = new GithubLinkHandler(githubClient);
        Instant since = Instant.parse("2020-01-01T00:00:00Z");

        GithubClient.GithubIssueResponse issueLater = new GithubClient.GithubIssueResponse(
                1L,
                "issue-later",
                "body",
                Instant.parse("2020-01-05T00:00:00Z"),
                new GithubClient.GithubUser("alice"),
                null);
        GithubClient.GithubPullResponse prEarlier = new GithubClient.GithubPullResponse(
                2L, "pr-earlier", "body", Instant.parse("2020-01-03T00:00:00Z"), new GithubClient.GithubUser("bob"));

        when(githubClient.getIssues(eq("owner"), eq("repo"), eq("all"), anyString()))
                .thenReturn(List.of(issueLater));
        when(githubClient.getPulls(eq("owner"), eq("repo"), eq("all"), eq("created"), eq("desc"), any()))
                .thenReturn(List.of(prEarlier));

        List<LinkEvent> events = handler.check("https://github.com/owner/repo", since);

        assertThat(events).hasSize(2);
        assertThat(events.get(0).createdAt()).isEqualTo(Instant.parse("2020-01-03T00:00:00Z"));
        assertThat(events.get(1).createdAt()).isEqualTo(Instant.parse("2020-01-05T00:00:00Z"));
    }

    @Test
    void followsNextPageAndKeepsSourceId() {
        var client = mock(GithubClient.class);
        var resilient = new ResilientGithubClient(
                client,
                io.github.resilience4j.retry.Retry.ofDefaults("test"),
                io.github.resilience4j.circuitbreaker.CircuitBreaker.ofDefaults("test"),
                mock(io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics.class));
        String since = Instant.EPOCH.toString();
        var issue = new GithubClient.GithubIssueResponse(42L, "title", "body", Instant.ofEpochSecond(2), null, null);
        when(client.getIssues("test", "repo", "all", since, 1, 100))
                .thenReturn(org.springframework.http.ResponseEntity.ok()
                        .header("Link", "<page2>; rel=\"next\"")
                        .body(List.of()));
        when(client.getIssues("test", "repo", "all", since, 2, 100))
                .thenReturn(org.springframework.http.ResponseEntity.ok(List.of(issue)));
        when(client.getPulls("test", "repo", "all", "created", "desc", 1, 100))
                .thenReturn(org.springframework.http.ResponseEntity.ok(List.of()));
        assertThat(new GithubLinkHandler(resilient).check("https://github.com/test/repo", Instant.EPOCH))
                .extracting(LinkEvent::eventId)
                .containsExactly("github:issue:42");
    }
}
