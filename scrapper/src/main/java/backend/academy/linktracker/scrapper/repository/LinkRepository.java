package backend.academy.linktracker.scrapper.repository;

import backend.academy.linktracker.scrapper.model.TrackedLink;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

@Repository
public class LinkRepository {

    private final Map<Long, TrackedLink> links = new ConcurrentHashMap<>();
    private final AtomicLong idSequence = new AtomicLong(1);

    public TrackedLink save(long chatId, String url, List<String> tags) {
        long id = idSequence.getAndIncrement();
        TrackedLink link = new TrackedLink(id, chatId, url, tags, Instant.now());
        links.put(id, link);
        return link;
    }

    public Optional<TrackedLink> findByChatIdAndUrl(long chatId, String url) {
        return links.values().stream()
            .filter(l -> l.chatId() == chatId && l.url().equals(url))
            .findFirst();
    }

    public List<TrackedLink> findByChatId(long chatId) {
        return links.values().stream()
            .filter(l -> l.chatId() == chatId)
            .toList();
    }

    public Optional<TrackedLink> deleteByIdAndChatId(long id, long chatId) {
        TrackedLink link = links.get(id);
        if (link != null && link.chatId() == chatId) {
            links.remove(id);
            return Optional.of(link);
        }
        return Optional.empty();
    }

    public Optional<TrackedLink> deleteByChatIdAndUrl(long chatId, String url) {
        Optional<TrackedLink> found = findByChatIdAndUrl(chatId, url);
        found.ifPresent(l -> links.remove(l.id()));
        return found;
    }

    public List<TrackedLink> findAll() {
        return new ArrayList<>(links.values());
    }

    public void updateLastChecked(long id, Instant lastChecked) {
        TrackedLink link = links.get(id);
        if (link != null) {
            links.put(id, new TrackedLink(link.id(), link.chatId(), link.url(), link.tags(), lastChecked));
        }
    }
}
