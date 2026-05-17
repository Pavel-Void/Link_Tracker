package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.dto.RawLinkUpdate;
import org.springframework.stereotype.Service;

@Service
public class RawUpdateProcessor {

    private final UpdateFilter updateFilter;
    private final SummarizationService summarizationService;

    public RawUpdateProcessor(UpdateFilter updateFilter, SummarizationService summarizationService) {
        this.updateFilter = updateFilter;
        this.summarizationService = summarizationService;
    }

    public ProcessedLinkUpdate process(RawLinkUpdate update) {
        if (!updateFilter.shouldKeep(update)) {
            return null;
        }
        String summary = summarizationService.maybeSummarize(update.description());
        return new ProcessedLinkUpdate(update.id(), update.url(), summary, update.tgChatIds(), "HIGH");
    }
}
