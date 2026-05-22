package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.properties.AiAgentGroupingProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class GroupingService {

    private final long windowMs;
    private final Clock clock;
    private final Map<Long, Bucket> buckets = new HashMap<>();

    public GroupingService(AiAgentGroupingProperties properties, Clock clock) {
        this.windowMs = properties.getWindowMs();
        this.clock = clock;
    }

    public synchronized List<ProcessedLinkUpdate> add(List<ProcessedLinkUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return List.of();
        }
        if (windowMs <= 0) {
            return updates;
        }
        long now = clock.millis();
        List<ProcessedLinkUpdate> ready = new ArrayList<>();
        for (ProcessedLinkUpdate update : updates) {
            processUpdate(update, now, ready);
        }
        return ready;
    }

    private void processUpdate(ProcessedLinkUpdate update, long now, List<ProcessedLinkUpdate> ready) {
        if (update == null) {
            return;
        }
        List<Long> chatIds = update.tgChatIds();
        if (chatIds == null || chatIds.isEmpty()) {
            return;
        }
        for (Long chatId : chatIds) {
            processChatId(update, chatId, now, ready);
        }
    }

    private void processChatId(ProcessedLinkUpdate update, Long chatId, long now, List<ProcessedLinkUpdate> ready) {
        if (chatId == null) {
            return;
        }
        Bucket bucket = buckets.get(chatId);
        if (bucket != null && isExpired(bucket, now)) {
            ready.add(buildAggregated(chatId, bucket));
            buckets.remove(chatId);
            bucket = null;
        }
        if (bucket == null) {
            bucket = new Bucket(now);
            buckets.put(chatId, bucket);
        }
        bucket.items.add(toSingleChatUpdate(update, chatId));
    }

    public synchronized List<ProcessedLinkUpdate> flushExpired() {
        if (windowMs <= 0 || buckets.isEmpty()) {
            return List.of();
        }
        long now = clock.millis();
        List<Long> expired = new ArrayList<>();
        List<ProcessedLinkUpdate> ready = new ArrayList<>();
        for (Map.Entry<Long, Bucket> entry : buckets.entrySet()) {
            if (isExpired(entry.getValue(), now)) {
                ready.add(buildAggregated(entry.getKey(), entry.getValue()));
                expired.add(entry.getKey());
            }
        }
        for (Long chatId : expired) {
            buckets.remove(chatId);
        }
        return ready;
    }

    private boolean isExpired(Bucket bucket, long now) {
        return now - bucket.startMs >= windowMs;
    }

    private ProcessedLinkUpdate toSingleChatUpdate(ProcessedLinkUpdate update, Long chatId) {
        return new ProcessedLinkUpdate(
            update.id(),
            update.url(),
            update.description(),
            List.of(chatId),
            update.priority());
    }

    private ProcessedLinkUpdate buildAggregated(Long chatId, Bucket bucket) {
        if (bucket.items.isEmpty()) {
            return new ProcessedLinkUpdate(null, null, null, List.of(chatId), Priority.MEDIUM.name());
        }
        if (bucket.items.size() == 1) {
            return bucket.items.getFirst();
        }
        String description = buildNumberedList(bucket.items);
        Priority maxPriority = maxPriority(bucket.items);
        ProcessedLinkUpdate first = bucket.items.getFirst();
        return new ProcessedLinkUpdate(
            first.id(),
            first.url(),
            description,
            List.of(chatId),
            maxPriority.name());
    }

    private String buildNumberedList(List<ProcessedLinkUpdate> items) {
        StringBuilder sb = new StringBuilder();
        int index = 1;
        for (ProcessedLinkUpdate item : items) {
            String text = item.description() == null ? "" : item.description();
            sb.append(index).append(". ").append(text);
            if (index < items.size()) {
                sb.append(System.lineSeparator());
            }
            index++;
        }
        return sb.toString();
    }

    private Priority maxPriority(List<ProcessedLinkUpdate> items) {
        Priority current = Priority.MEDIUM;
        for (ProcessedLinkUpdate item : items) {
            current = Priority.max(current, Priority.fromString(item.priority()));
        }
        return current;
    }

    private static final class Bucket {
        private final long startMs;
        private final List<ProcessedLinkUpdate> items = new ArrayList<>();

        private Bucket(long startMs) {
            this.startMs = startMs;
        }
    }
}
