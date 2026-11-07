package io.github.pavelvoid.linktracker.bot.service;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class ProcessedUpdatesStore {

    private final Set<UpdateKey> processedUpdates = ConcurrentHashMap.newKeySet();

    public boolean markProcessingStarted(LinkUpdate update) {
        if (update == null || update.id() == null) {
            return false;
        }
        UpdateKey key = new UpdateKey(update.id(), Objects.hashCode(update.description()));
        return processedUpdates.add(key);
    }

    public void forget(LinkUpdate update) {
        if (update != null && update.id() != null) {
            processedUpdates.remove(new UpdateKey(update.id(), Objects.hashCode(update.description())));
        }
    }

    private record UpdateKey(long linkId, int descriptionHash) {}
}
