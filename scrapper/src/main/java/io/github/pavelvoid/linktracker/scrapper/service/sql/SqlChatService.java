package io.github.pavelvoid.linktracker.scrapper.service.sql;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlChatRepository;
import io.github.pavelvoid.linktracker.scrapper.service.ChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlChatService implements ChatService {

    private final SqlChatRepository repo;
    private final ScrapperMetrics metrics;

    public SqlChatService(SqlChatRepository repo, ScrapperMetrics metrics) {
        this.repo = repo;
        this.metrics = metrics;
    }

    @Override
    public void register(long chatId) {
        long start = System.currentTimeMillis();
        try {
            repo.insert(chatId);
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    @Override
    public void delete(long chatId) {
        long start = System.currentTimeMillis();
        try {
            repo.delete(chatId);
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    @Override
    public boolean isRegistered(long chatId) {
        long start = System.currentTimeMillis();
        try {
            return repo.exists(chatId);
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }
}
