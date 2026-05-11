package backend.academy.linktracker.scrapper.scheduler.handler;

import backend.academy.linktracker.scrapper.client.GithubClient;
import backend.academy.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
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

    private final GithubClient githubClient;

    @Override
    public boolean supports(String url) {
        return url != null && GITHUB_PATTERN.matcher(url).matches();
    }

    @Override
    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        if (sinceExclusive == null) sinceExclusive = Instant.EPOCH;

        var m = GITHUB_PATTERN.matcher(url);
        if (!m.matches()) return List.of();
        String owner = m.group(1);
        String repo = m.group(2);

        List<LinkEvent> events = new ArrayList<>();

        String sinceIso = sinceExclusive.toString();
        List<GithubClient.GithubIssueResponse> issues = githubClient.getIssues(owner, repo, "all", sinceIso);
        if (issues != null) {
            for (var issue : issues) {
                if (issue.pullRequest() != null) continue;
                if (issue.createdAt() != null && !issue.createdAt().isAfter(sinceExclusive)) continue;

                events.add(new LinkEvent(
                        "GitHub",
                        "Issue",
                        issue.title(),
                        issue.user() != null ? issue.user().login() : null,
                        issue.createdAt(),
                        LinkHandler.preview200(issue.body())));
            }
        }

        List<GithubClient.GithubPullResponse> pulls = githubClient.getPulls(owner, repo, "all", "created", "desc");
        if (pulls != null) {
            for (var pr : pulls) {
                if (pr.createdAt() != null && !pr.createdAt().isAfter(sinceExclusive)) {
                    break;
                }

                events.add(new LinkEvent(
                        "GitHub",
                        "Pull Request",
                        pr.title(),
                        pr.user() != null ? pr.user().login() : null,
                        pr.createdAt(),
                        LinkHandler.preview200(pr.body())));
            }
        }

        events.sort(Comparator.comparing(LinkEvent::createdAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }
}
