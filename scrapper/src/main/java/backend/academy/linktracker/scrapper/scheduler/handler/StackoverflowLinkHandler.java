package backend.academy.linktracker.scrapper.scheduler.handler;

import backend.academy.linktracker.scrapper.client.StackoverflowClient;
import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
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
@Order(20)
@RequiredArgsConstructor
public class StackoverflowLinkHandler implements LinkHandler {

    private static final Pattern STACKOVERFLOW_PATTERN =
            Pattern.compile("https?://stackoverflow\\.com/questions/(\\d+).*");

    private static final String SO_SITE = "stackoverflow";
    private static final String SO_QUESTION_FILTER = "default";
    private static final String SO_POST_FILTER = "withbody";

    private final StackoverflowClient stackoverflowClient;
    private final StackoverflowProperties stackoverflowProperties;

    @Override
    public boolean supports(String url) {
        return url != null && STACKOVERFLOW_PATTERN.matcher(url).matches();
    }

    @Override
    public List<LinkEvent> check(String url, Instant sinceExclusive) {
        if (sinceExclusive == null) sinceExclusive = Instant.EPOCH;

        var m = STACKOVERFLOW_PATTERN.matcher(url);
        if (!m.matches()) return List.of();

        long questionId;
        try {
            questionId = Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return List.of();
        }

        List<LinkEvent> events = new ArrayList<>();

        String key = stackoverflowProperties.getKey();
        String token = stackoverflowProperties.getAccessToken();

        var qResp = stackoverflowClient.getQuestion(questionId, SO_SITE, key, token, SO_QUESTION_FILTER);
        String title = (qResp != null && qResp.items() != null && !qResp.items().isEmpty())
                ? qResp.items().getFirst().title()
                : null;

        var aResp = stackoverflowClient.getAnswers(questionId, SO_SITE, key, token, SO_POST_FILTER);
        if (aResp != null && aResp.items() != null) {
            for (var a : aResp.items()) {
                Instant created = a.creationDate();
                if (created != null && !created.isAfter(sinceExclusive)) continue;

                String body = a.bodyMarkdown() != null ? a.bodyMarkdown() : a.body();
                events.add(new LinkEvent(
                        "StackOverflow",
                        "Answer",
                        title,
                        a.owner() != null ? a.owner().displayName() : null,
                        created,
                        LinkHandler.preview200(body)));
            }
        }

        var cResp = stackoverflowClient.getComments(questionId, SO_SITE, key, token, SO_POST_FILTER);
        if (cResp != null && cResp.items() != null) {
            for (var c : cResp.items()) {
                Instant created = c.creationDate();
                if (created != null && !created.isAfter(sinceExclusive)) continue;

                String body = c.bodyMarkdown() != null ? c.bodyMarkdown() : c.body();
                events.add(new LinkEvent(
                        "StackOverflow",
                        "Comment",
                        title,
                        c.owner() != null ? c.owner().displayName() : null,
                        created,
                        LinkHandler.preview200(body)));
            }
        }

        events.sort(Comparator.comparing(LinkEvent::createdAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }
}
