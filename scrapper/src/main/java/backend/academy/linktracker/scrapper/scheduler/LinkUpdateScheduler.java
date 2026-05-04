package backend.academy.linktracker.scrapper.scheduler;

import backend.academy.linktracker.scrapper.client.BotClient;
import backend.academy.linktracker.scrapper.client.GithubClient;
import backend.academy.linktracker.scrapper.client.StackoverflowClient;
import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LinkUpdateScheduler {

    private static final Pattern GITHUB_PATTERN = Pattern.compile("https?://github\\.com/([^/]+)/([^/]+).*");
    private static final Pattern STACKOVERFLOW_PATTERN =
            Pattern.compile("https?://stackoverflow\\.com/questions/(\\d+).*");

    private final LinkUpdateUseCase useCase;
    private final GithubClient githubClient;
    private final StackoverflowClient stackoverflowClient;
    private final BotClient botClient;
    private final StackoverflowProperties stackoverflowProperties;

    @Scheduled(fixedDelayString = "${app.scheduler.interval:60000}")
    public void checkUpdates() {
        int pageSize = 100;
        List<LinkUpdateUseCase.LinkToCheck> links = useCase.findLinksToCheck(pageSize);

        for (var link : links) {
            try {
                checkLink(link);
            } catch (Exception e) {
                log.atError()
                        .addKeyValue("event", "scheduler_link_error")
                        .addKeyValue("url", link.url())
                        .setCause(e)
                        .log("Ошибка при проверке ссылки");
            }
        }
    }

    private void checkLink(LinkUpdateUseCase.LinkToCheck link) {
        Instant lastUpdated = null;

        var gh = GITHUB_PATTERN.matcher(link.url());
        var so = STACKOVERFLOW_PATTERN.matcher(link.url());

        if (gh.matches()) {
            String owner = gh.group(1);
            String repo = gh.group(2);
            GithubClient.GithubRepoResponse ghResponse = githubClient.getRepository(owner, repo);
            lastUpdated = ghResponse != null ? ghResponse.updatedAt() : null;
        } else if (so.matches()) {
            long questionId = Long.parseLong(so.group(1));
            StackoverflowClient.StackoverflowResponse soResponse = stackoverflowClient.getQuestion(
                    questionId,
                    "stackoverflow",
                    stackoverflowProperties.getKey(),
                    stackoverflowProperties.getAccessToken());
            lastUpdated = soResponse != null
                            && soResponse.items() != null
                            && !soResponse.items().isEmpty()
                    ? soResponse.items().getFirst().lastActivityDate()
                    : null;
        }

        Instant lastChecked = link.lastCheckedAt() != null ? link.lastCheckedAt() : Instant.EPOCH;

        Instant lastCheckedTruncated = lastChecked.truncatedTo(ChronoUnit.SECONDS);
        Instant lastUpdatedTruncated = lastUpdated != null ? lastUpdated.truncatedTo(ChronoUnit.SECONDS) : null;

        if (lastUpdatedTruncated != null && lastUpdatedTruncated.isAfter(lastCheckedTruncated)) {
            List<Long> chatIds = useCase.findChatIdsByLinkId(link.linkId());

            botClient.sendUpdate(new LinkUpdate(link.linkId(), link.url(), "Обнаружены новые обновления", chatIds));

            useCase.updateLastChecked(link.linkId(), lastUpdated);
        }
    }
}
