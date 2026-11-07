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
        String summary = summarizationService.maybeSummarize(update.description());
        Priority priority = prioritizer.prioritize(update.description());

        List<Long> chatIds = update.tgChatIds();
        if (chatIds == null || chatIds.isEmpty()) {
            return List.of();
        }
        return List.of(new ProcessedLinkUpdate(update.id(), update.url(), summary, chatIds, priority.name()));
    }
}
