package backend.academy.linktracker.scrapper.scheduler;

import backend.academy.linktracker.scrapper.client.BotClient;
import backend.academy.linktracker.scrapper.client.GithubClient;
import backend.academy.linktracker.scrapper.client.StackoverflowClient;
import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.model.TrackedLink;
import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
import backend.academy.linktracker.scrapper.repository.LinkRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LinkUpdateScheduler {

    private static final Pattern GITHUB_PATTERN =
        Pattern.compile("https?://github\\.com/([^/]+)/([^/]+).*");
    private static final Pattern STACKOVERFLOW_PATTERN =
        Pattern.compile("https?://stackoverflow\\.com/questions/(\\d+).*");

    private final LinkRepository linkRepository;
    private final GithubClient githubClient;
    private final StackoverflowClient stackoverflowClient;
    private final BotClient botClient;
    private final StackoverflowProperties stackoverflowProperties;

    @Scheduled(fixedDelayString = "${app.scheduler.interval:60000}")
    public void checkUpdates() {
        log.atInfo()
            .addKeyValue("event", "scheduler_run")
            .log("Запуск проверки обновлений ссылок");

        List<TrackedLink> links = linkRepository.findAll();

        Map<String, TrackedLink> uniqueByUrl = links.stream()
            .collect(Collectors.toMap(
                TrackedLink::url,
                l -> l,
                (existing, replacement) -> existing
            ));

        for (TrackedLink link : uniqueByUrl.values()) {
            try {
                checkLink(link, links);
            } catch (Exception e) {
                log.atError()
                    .addKeyValue("event", "scheduler_link_error")
                    .addKeyValue("url", link.url())
                    .setCause(e)
                    .log("Ошибка при проверке ссылки");
            }
        }
    }

    private void checkLink(TrackedLink link, List<TrackedLink> allLinks) {
        Instant lastUpdated = null;

        Matcher githubMatcher = GITHUB_PATTERN.matcher(link.url());
        Matcher soMatcher = STACKOVERFLOW_PATTERN.matcher(link.url());

        if (githubMatcher.matches()) {
            String owner = githubMatcher.group(1);
            String repo = githubMatcher.group(2);
            GithubClient.GithubRepoResponse ghResponse = githubClient.getRepository(owner, repo);
            lastUpdated = ghResponse != null ? ghResponse.updatedAt() : null;
        } else if (soMatcher.matches()) {
            long questionId = Long.parseLong(soMatcher.group(1));
            StackoverflowClient.StackoverflowResponse soResponse = stackoverflowClient.getQuestion(
                questionId,
                "stackoverflow",
                stackoverflowProperties.getKey(),
                stackoverflowProperties.getAccessToken()
            );
            lastUpdated = soResponse != null
                && soResponse.items() != null
                && !soResponse.items().isEmpty()
                ? soResponse.items().getFirst().lastActivityDate()
                : null;
        }

        Instant lastCheckedTruncated = link.lastChecked().truncatedTo(ChronoUnit.SECONDS);
        Instant lastUpdatedTruncated = lastUpdated != null
            ? lastUpdated.truncatedTo(ChronoUnit.SECONDS)
            : null;

        if (lastUpdatedTruncated != null && lastUpdatedTruncated.isAfter(lastCheckedTruncated)) {
            log.atInfo()
                .addKeyValue("event", "link_updated")
                .addKeyValue("url", link.url())
                .addKeyValue("lastUpdated", lastUpdated)
                .log("Обнаружено обновление ссылки");

            List<TrackedLink> sameUrlLinks = allLinks.stream()
                .filter(l -> l.url().equals(link.url()))
                .toList();

            List<Long> chatIds = sameUrlLinks.stream()
                .map(TrackedLink::chatId)
                .toList();

            botClient.sendUpdate(new LinkUpdate(link.id(), link.url(),
                "Обнаружены новые обновления", chatIds));

            final Instant finalLastUpdated = lastUpdated;
            sameUrlLinks.forEach(l -> linkRepository.updateLastChecked(l.id(), finalLastUpdated));
        }
    }
}
