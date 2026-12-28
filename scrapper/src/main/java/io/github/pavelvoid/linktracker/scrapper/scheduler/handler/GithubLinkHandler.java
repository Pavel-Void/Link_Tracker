package io.github.pavelvoid.linktracker.scrapper.scheduler.handler;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientGithubClient;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
@RequiredArgsConstructor
public class GithubLinkHandler implements LinkHandler {

    private static final Pattern GITHUB_PATTERN = Pattern.compile("https?://github\\.com/([^/]+)/([^/]+).*");

    private final ResilientGithubClient githubClient;

    @Override
    public boolean supports(String url) {
        return url != null && GITHUB_PATTERN.matcher(url).matches();
    }

    @Override
    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        Instant since = sinceExclusive == null ? Instant.EPOCH : sinceExclusive;

        RepoId repoId = parseRepoId(url);
        if (repoId == null) return List.of();
        if (githubClient.restrictedRepository(repoId.owner(), repoId.repo())) return List.of();

        List<LinkEvent> events = new ArrayList<>();
        collectIssues(events, repoId, since);
        collectPulls(events, repoId, since);

        events.sort(Comparator.comparing(LinkEvent::createdAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }

    private RepoId parseRepoId(String url) {
        if (url == null) return null;
        var matcher = GITHUB_PATTERN.matcher(url);
        if (!matcher.matches()) return null;
        return new RepoId(matcher.group(1), matcher.group(2));
    }

    private void collectIssues(List<LinkEvent> events, RepoId repoId, Instant since) {
        String sinceIso = since.truncatedTo(ChronoUnit.SECONDS).toString();
        List<io.github.pavelvoid.linktracker.scrapper.client.GithubClient.GithubIssueResponse> issues =
                githubClient.getIssues(repoId.owner(), repoId.repo(), "all", sinceIso);
        for (var issue : issues) {
            boolean skip = issue.pullRequest() != null
                    || (issue.createdAt() != null && !issue.createdAt().isAfter(since));
            if (skip) {
                continue;
            }

            events.add(new LinkEvent(
                    "GitHub",
                    "Issue",
                    issue.title(),
                    issue.user() != null ? issue.user().login() : null,
                    issue.createdAt(),
                    LinkHandler.preview200(issue.body()),
                    "github:issue:" + issue.id()));
        }
    }

    private void collectPulls(List<LinkEvent> events, RepoId repoId, Instant since) {
        List<io.github.pavelvoid.linktracker.scrapper.client.GithubClient.GithubPullResponse> pulls =
                githubClient.getPulls(repoId.owner(), repoId.repo(), "all", "created", "desc", since);
        for (var pr : pulls) {
            if (pr.createdAt() != null && !pr.createdAt().isAfter(since)) {
                break;
            }

            events.add(new LinkEvent(
                    "GitHub",
                    "Pull Request",
                    pr.title(),
                    pr.user() != null ? pr.user().login() : null,
                    pr.createdAt(),
                    LinkHandler.preview200(pr.body()),
                    "github:pull:" + pr.id()));
        }
    }

    private record RepoId(String owner, String repo) {}
}
