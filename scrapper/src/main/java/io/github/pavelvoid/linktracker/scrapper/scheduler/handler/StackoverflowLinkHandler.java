package io.github.pavelvoid.linktracker.scrapper.scheduler.handler;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientStackoverflowClient;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(20)
@RequiredArgsConstructor
public class StackoverflowLinkHandler implements LinkHandler {

    private static final Pattern STACKOVERFLOW_PATTERN =
            Pattern.compile("https?://stackoverflow\\.com/questions/(\\d+).*");

    private static final String SO_SITE = "stackoverflow";
    private static final String SO_QUESTION_FILTER = "default";
    private static final String SO_POST_FILTER = "withbody";

    private final ResilientStackoverflowClient stackoverflowClient;

    @Override
    public boolean supports(String url) {
        return url != null && STACKOVERFLOW_PATTERN.matcher(url).matches();
    }

    @Override
    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        Instant since = sinceExclusive == null ? Instant.EPOCH : sinceExclusive;

        Long questionId = parseQuestionId(url);
        if (questionId == null) return List.of();

        String title = resolveTitle(questionId);

        List<LinkEvent> events = new ArrayList<>();
        collectAnswers(events, questionId, title, since);
        collectComments(events, questionId, title, since);

        events.sort(Comparator.comparing(LinkEvent::createdAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }

    private Long parseQuestionId(String url) {
        if (url == null) return null;
        var matcher = STACKOVERFLOW_PATTERN.matcher(url);
        if (!matcher.matches()) return null;
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String resolveTitle(long questionId) {
        var qResp = stackoverflowClient.getQuestion(questionId, SO_SITE, SO_QUESTION_FILTER);
        if (qResp == null || qResp.items() == null || qResp.items().isEmpty()) {
            return null;
        }
        return qResp.items().getFirst().title();
    }

    private void collectAnswers(List<LinkEvent> events, long questionId, String title, Instant since) {
        for (int page = 1; ; page++) {
            var aResp =
                    stackoverflowClient.getAnswers(questionId, SO_SITE, SO_POST_FILTER, page, since.getEpochSecond());
            if (aResp == null || aResp.items() == null)
                throw new IllegalStateException("Empty Stack Exchange response");

            for (var a : aResp.items()) {
                Instant created = a.creationDate();
                if (created != null && !created.isAfter(since)) continue;

                String body = a.bodyMarkdown() != null ? a.bodyMarkdown() : a.body();
                events.add(new LinkEvent(
                        "StackOverflow",
                        "Answer",
                        title,
                        a.owner() != null ? a.owner().displayName() : null,
                        created,
                        LinkHandler.preview200(body),
                        "stackoverflow:answer:" + a.answerId()));
            }
            if (!aResp.hasMore()) return;
        }
    }

    private void collectComments(List<LinkEvent> events, long questionId, String title, Instant since) {
        for (int page = 1; ; page++) {
            var cResp =
                    stackoverflowClient.getComments(questionId, SO_SITE, SO_POST_FILTER, page, since.getEpochSecond());
            if (cResp == null || cResp.items() == null)
                throw new IllegalStateException("Empty Stack Exchange response");

            for (var c : cResp.items()) {
                Instant created = c.creationDate();
                if (created != null && !created.isAfter(since)) continue;

                String body = c.bodyMarkdown() != null ? c.bodyMarkdown() : c.body();
                events.add(new LinkEvent(
                        "StackOverflow",
                        "Comment",
                        title,
                        c.owner() != null ? c.owner().displayName() : null,
                        created,
                        LinkHandler.preview200(body),
                        "stackoverflow:comment:" + c.commentId()));
            }
            if (!cResp.hasMore()) return;
        }
    }
}
