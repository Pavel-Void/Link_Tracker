package backend.academy.linktracker.scrapper.repository.sql;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlChatRepository {
    private final JdbcClient jdbc;
    private final ScrapperMetrics metrics;

    public SqlChatRepository(JdbcClient jdbc, ScrapperMetrics metrics) {
        this.jdbc = jdbc;
        this.metrics = metrics;
    }

    public boolean exists(long chatId) {
        long start = System.currentTimeMillis();
        try {
            Integer one = jdbc.sql("select 1 from chats where id = :id")
                .param("id", chatId)
                .query(Integer.class)
                .optional()
                .orElse(null);
            return one != null;
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    public void insert(long chatId) throws DuplicateKeyException {
        long start = System.currentTimeMillis();
        try {
            jdbc.sql("insert into chats(id) values (:id)").param("id", chatId).update();
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }

    public int delete(long chatId) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("delete from chats where id = :id").param("id", chatId).update();
        } finally {
            metrics.recordRequestDuration("database", "chats", System.currentTimeMillis() - start);
        }
    }
}
