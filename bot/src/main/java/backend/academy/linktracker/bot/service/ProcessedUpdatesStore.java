package backend.academy.linktracker.bot.service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class ProcessedUpdatesStore {

    private final Set<Long> processedUpdateIds = ConcurrentHashMap.newKeySet();

    public boolean markProcessingStarted(Long updateId) {
        if (updateId == null) {
            return false;
        }
        return processedUpdateIds.add(updateId);
    }

    public void forget(Long updateId) {
        if (updateId != null) {
            processedUpdateIds.remove(updateId);
        }
    }
}
