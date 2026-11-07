package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentGroupingProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class GroupingService {

    private final long windowMs;
    private final Clock clock;
    private final Map<String, Bucket> buckets = new HashMap<>();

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
        String key = keyFor(chatIds);
        Bucket bucket = buckets.get(key);
        if (bucket != null && isExpired(bucket, now)) {
            ready.add(buildAggregated(bucket));
            buckets.remove(key);
            bucket = null;
        }
        if (bucket == null) {
            bucket = new Bucket(now, normalizeChatIds(chatIds));
            buckets.put(key, bucket);
        }
        bucket.items.add(update);
    }

    public synchronized List<ProcessedLinkUpdate> flushExpired() {
        if (windowMs <= 0 || buckets.isEmpty()) {
            return List.of();
        }
        long now = clock.millis();
        List<String> expired = new ArrayList<>();
        List<ProcessedLinkUpdate> ready = new ArrayList<>();
        for (Map.Entry<String, Bucket> entry : buckets.entrySet()) {
            if (isExpired(entry.getValue(), now)) {
                ready.add(buildAggregated(entry.getValue()));
                expired.add(entry.getKey());
            }
        }
        for (String key : expired) {
            buckets.remove(key);
        }
        return ready;
    }

    private boolean isExpired(Bucket bucket, long now) {
        return now - bucket.startMs >= windowMs;
    }

    private ProcessedLinkUpdate buildAggregated(Bucket bucket) {
        if (bucket.items.isEmpty()) {
            return new ProcessedLinkUpdate(null, null, null, bucket.chatIds, Priority.MEDIUM.name());
        }
        if (bucket.items.size() == 1) {
            return bucket.items.getFirst();
        }
        String description = buildNumberedList(bucket.items);
        Priority maxPriority = maxPriority(bucket.items);
        ProcessedLinkUpdate first = bucket.items.getFirst();
        return new ProcessedLinkUpdate(first.id(), first.url(), description, bucket.chatIds, maxPriority.name());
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

    private static String keyFor(List<Long> chatIds) {
        return chatIds.stream()
                .filter(Objects::nonNull)
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private static List<Long> normalizeChatIds(List<Long> chatIds) {
        return chatIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }

    private static final class Bucket {
        private final long startMs;
        private final List<Long> chatIds;
        private final List<ProcessedLinkUpdate> items = new ArrayList<>();

        private Bucket(long startMs, List<Long> chatIds) {
            this.startMs = startMs;
            this.chatIds = chatIds;
        }
    }
}
