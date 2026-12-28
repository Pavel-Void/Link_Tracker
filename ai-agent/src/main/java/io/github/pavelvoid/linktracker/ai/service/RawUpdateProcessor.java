package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RawUpdateProcessor {

    private final UpdateFilter updateFilter;
    private final SummarizationService summarizationService;
    private final UpdatePrioritizer prioritizer;

    public RawUpdateProcessor(
            UpdateFilter updateFilter, SummarizationService summarizationService, UpdatePrioritizer prioritizer) {
        this.updateFilter = updateFilter;
        this.summarizationService = summarizationService;
        this.prioritizer = prioritizer;
    }

    public List<ProcessedLinkUpdate> process(RawLinkUpdate update) {
        if (!updateFilter.shouldKeep(update)) {
            return List.of();
        }
        List<Long> chatIds = update.tgChatIds();
        if (chatIds == null
                || chatIds.isEmpty()
                || chatIds.stream().anyMatch(java.util.Objects::isNull)
                || update.id() == null
                || update.url() == null
                || update.url().isBlank()) {
            throw new IllegalArgumentException("Invalid notification recipients or link");
        }
        String summary = summarizationService.maybeSummarize(update.url(), update.description());
        Priority priority = prioritizer.prioritize(update.description());
        return List.of(new ProcessedLinkUpdate(
                update.id(), update.url(), summary, chatIds, priority.name(), update.eventId()));
    }
}
