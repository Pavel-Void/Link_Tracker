package io.github.pavelvoid.linktracker.scrapper.service.orm;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.ChatJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.ChatEntity;
import io.github.pavelvoid.linktracker.scrapper.service.ChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmChatService implements ChatService {

    private final ChatJpaRepository repo;
    private final ScrapperMetrics metrics;

    public OrmChatService(ChatJpaRepository repo, ScrapperMetrics metrics) {
        this.repo = repo;
        this.metrics = metrics;
    }

    @Override
    public void register(long chatId) {
        long start = System.currentTimeMillis();
        try {
            repo.save(new ChatEntity(chatId));
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    @Override
    public void delete(long chatId) {
        long start = System.currentTimeMillis();
        try {
            repo.deleteById(chatId);
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    @Override
    public boolean isRegistered(long chatId) {
        long start = System.currentTimeMillis();
        try {
            return repo.existsById(chatId);
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }
}
