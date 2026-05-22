package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.dto.RawLinkUpdate;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RawUpdateProcessor {

    private final UpdateFilter updateFilter;
    private final SummarizationService summarizationService;
    private final UpdatePrioritizer prioritizer;

    public RawUpdateProcessor(
        UpdateFilter updateFilter,
        SummarizationService summarizationService,
        UpdatePrioritizer prioritizer) {
        this.updateFilter = updateFilter;
        this.summarizationService = summarizationService;
        this.prioritizer = prioritizer;
    }

    public List<ProcessedLinkUpdate> process(RawLinkUpdate update) {
        if (!updateFilter.shouldKeep(update)) {
            return List.of();
        }
        String summary = summarizationService.maybeSummarize(update.description());
        Priority priority = prioritizer.prioritize(summary);

        List<Long> chatIds = update.tgChatIds();
        if (chatIds == null || chatIds.isEmpty()) {
            return List.of();
        }
        return chatIds.stream()
            .filter(Objects::nonNull)
            .map(chatId -> new ProcessedLinkUpdate(
                update.id(),
                update.url(),
                summary,
                List.of(chatId),
                priority.name()))
            .toList();
    }
}
