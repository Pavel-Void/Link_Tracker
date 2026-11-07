package io.github.pavelvoid.linktracker.scrapper.scheduler;

import static org.apache.commons.collections4.ListUtils.partition;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.properties.SchedulerProperties;
import io.github.pavelvoid.linktracker.scrapper.sender.MessageSender;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LinkUpdateScheduler {

    private final LinkUpdateUseCase useCase;
    private final LinkCheckerService checkerService;
    private final LinkEventFormatter formatter;
    private final MessageSender messageSender;
    private final NotificationDispatchService dispatchService;
    private final SchedulerProperties schedulerProperties;

    @Scheduled(fixedDelayString = "${app.scheduler.interval:60000}")
    public void checkUpdates() {
        int batchSize = schedulerProperties.getBatchSize();
        int parallelism = schedulerProperties.getParallelism();

        List<LinkUpdateUseCase.LinkToCheck> links = useCase.findLinksToCheck(batchSize);
        if (links == null || links.isEmpty()) return;

        List<FailedLink> failed = Collections.synchronizedList(new ArrayList<>());

        if (parallelism <= 1 || links.size() <= 1) {
            for (var link : links) {
                processOne(link, failed);
            }
        } else {
            ExecutorService pool = Executors.newFixedThreadPool(parallelism);
            try {
                List<Callable<Void>> tasks = splitToTasks(links, parallelism, failed);
                pool.invokeAll(tasks);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.atWarn()
                        .addKeyValue("event", "scheduler_interrupted")
                        .setCause(e)
                        .log("Планировщик прерван");
            } finally {
                pool.shutdown();
            }
        }

        sendFailureReportIfNeeded(failed);
    }

    private List<Callable<Void>> splitToTasks(
            List<LinkUpdateUseCase.LinkToCheck> links, int parallelism, List<FailedLink> failed) {
        int chunk = (int) Math.ceil((double) links.size() / Math.min(parallelism, links.size()));

        return partition(links, chunk).stream()
                .map(partition -> (Callable<Void>) () -> {
                    for (var link : partition) {
                        processOne(link, failed);
                    }
                    return null;
                })
                .toList();
    }

    private void processOne(LinkUpdateUseCase.LinkToCheck link, List<FailedLink> failed) {
        try {
            Instant lastChecked = link.lastCheckedAt() != null ? link.lastCheckedAt() : Instant.EPOCH;

            List<LinkEvent> events = checkerService.check(link.url(), lastChecked);
            if (events == null || events.isEmpty()) {
                useCase.updateLastChecked(link.linkId(), Instant.now());
                return;
            }

            List<Long> chatIds = useCase.findChatIdsByLinkId(link.linkId());
            if (chatIds == null || chatIds.isEmpty()) {
                useCase.updateLastChecked(link.linkId(), Instant.now());
                return;
            }

            for (LinkEvent event : events) {
                String description = formatter.format(List.of(event));
                String author = event.user();
                dispatchService.sendAndMarkChecked(
                        link.linkId(),
                        new LinkUpdate(link.linkId(), link.url(), description, author, chatIds),
                        Instant.now());
            }

        } catch (Exception e) {
            failed.add(new FailedLink(link.linkId(), link.url(), e.getClass().getSimpleName() + ": " + e.getMessage()));
            log.atError()
                    .addKeyValue("event", "scheduler_link_error")
                    .addKeyValue("url", link.url())
                    .setCause(e)
                    .log("Ошибка при обработке ссылки");
        }
    }

    private void sendFailureReportIfNeeded(List<FailedLink> failed) {
        long reportChatId = schedulerProperties.getReportChatId();
        if (reportChatId <= 0) return;
        if (failed == null || failed.isEmpty()) return;

        StringBuilder sb = new StringBuilder();
        sb.append("Scrapper: ошибки обработки ссылок: ").append(failed.size()).append("\n\n");
        for (FailedLink f : failed) {
            sb.append("- ")
                    .append(f.url())
                    .append("\n")
                    .append("  ")
                    .append(f.reason())
                    .append("\n");
        }

        messageSender.send(new LinkUpdate(-1L, "REPORT", sb.toString(), null, List.of(reportChatId)));
    }

    private record FailedLink(long linkId, String url, String reason) {}
}
