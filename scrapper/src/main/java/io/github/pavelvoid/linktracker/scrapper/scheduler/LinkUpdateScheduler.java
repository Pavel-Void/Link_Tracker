package io.github.pavelvoid.linktracker.scrapper.scheduler;

import static org.apache.commons.collections4.ListUtils.partition;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.properties.SchedulerProperties;
import io.github.pavelvoid.linktracker.scrapper.sender.MessageSender;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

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

    private ExecutorService workers;

    @PreDestroy
    public void stop() {
        if (workers != null) {
            workers.shutdownNow();
        }
    }

    @Scheduled(fixedDelayString = "${app.scheduler.poll-delay-ms:${app.scheduler.interval:60000}}")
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
            if (workers == null) {
                workers = Executors.newFixedThreadPool(
                        parallelism,
                        Thread.ofPlatform().daemon(true).name("link-check-", 0).factory());
            }
            List<Callable<Void>> tasks = links.stream()
                    .map(link -> (Callable<Void>) () -> {
                        processOne(link, failed);
                        return null;
                    })
                    .toList();
            try {
                for (Future<Void> task : workers.invokeAll(tasks)) {
                    task.get();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException e) {
                throw new IllegalStateException("Link check failed", e.getCause());
            }
        }

        sendFailureReportIfNeeded(failed);
    }

    private void processOne(LinkUpdateUseCase.LinkToCheck link, List<FailedLink> failed) {
        try {
            Instant checkedAt = Instant.now();
            Instant lastChecked = link.lastCheckedAt() != null ? link.lastCheckedAt() : Instant.EPOCH;

            List<LinkEvent> events = checkerService.check(link.url(), lastChecked);
            if (events == null || events.isEmpty()) {
                useCase.updateLastChecked(link.linkId(), checkedAt);
                return;
            }

            List<Long> chatIds = useCase.findChatIdsByLinkId(link.linkId());
            if (chatIds == null || chatIds.isEmpty()) {
                useCase.updateLastChecked(link.linkId(), checkedAt);
                return;
            }

            List<LinkUpdate> updates = new ArrayList<>();
            for (LinkEvent event : events) {
                String description = formatter.format(List.of(event));
                for (List<Long> recipients : partition(chatIds, 1000)) {
                    updates.add(new LinkUpdate(
                            link.linkId(),
                            link.url(),
                            description,
                            event.user(),
                            List.copyOf(recipients),
                            event.eventId()));
                }
            }
            dispatchService.sendAndMarkChecked(link.linkId(), updates, checkedAt);
        } catch (Exception e) {
            useCase.postpone(link.linkId());
            String errorType = e.getClass().getSimpleName();
            Integer httpStatus = e instanceof RestClientResponseException response
                    ? response.getStatusCode().value()
                    : null;
            failed.add(new FailedLink(link.linkId(), errorType));
            log.atError()
                    .addKeyValue("event", "scheduler_link_error")
                    .addKeyValue("linkId", link.linkId())
                    .addKeyValue("errorType", errorType)
                    .addKeyValue("httpStatus", httpStatus)
                    .log(
                            "Link check failed (linkId={}, errorType={}, httpStatus={})",
                            link.linkId(),
                            errorType,
                            httpStatus);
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
                    .append(f.linkId())
                    .append("\n")
                    .append("  ")
                    .append(f.reason())
                    .append("\n");
        }

        messageSender.send(new LinkUpdate(-1L, "REPORT", sb.toString(), null, List.of(reportChatId)));
    }

    private record FailedLink(long linkId, String reason) {}
}
