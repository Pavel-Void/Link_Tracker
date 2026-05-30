package backend.academy.linktracker.scrapper.repository.sql;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlSubscriptionRepository {

    private final JdbcClient jdbc;
    private final ScrapperMetrics metrics;

    public SqlSubscriptionRepository(JdbcClient jdbc, ScrapperMetrics metrics) {
        this.jdbc = jdbc;
        this.metrics = metrics;
    }

    public boolean exists(long chatId, long linkId) {
        long start = System.currentTimeMillis();
        try {
            Integer one = jdbc.sql("select 1 from subscriptions where chat_id=:c and link_id=:l")
                .param("c", chatId)
                .param("l", linkId)
                .query(Integer.class)
                .optional()
                .orElse(null);
            return one != null;
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    public void insert(long chatId, long linkId) {
        long start = System.currentTimeMillis();
        try {
            jdbc.sql("insert into subscriptions(chat_id, link_id) values (:c, :l)")
                .param("c", chatId)
                .param("l", linkId)
                .update();
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    public int deleteByChatIdAndUrl(long chatId, String url) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("""
                delete from subscriptions s
                using links l
                where s.link_id = l.id
                  and s.chat_id = :c
                  and l.url = :url
                """).param("c", chatId).param("url", url).update();
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    public List<Long> findChatIdsByLinkId(long linkId) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("select chat_id from subscriptions where link_id = :id")
                .param("id", linkId)
                .query(Long.class)
                .list();
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    public List<SqlLinkRepository.LinkRow> findLinksByChatId(long chatId) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("""
                select l.id, l.url, l.last_checked_at
                from subscriptions s
                join links l on l.id = s.link_id
                where s.chat_id = :c
                order by l.id
                """)
                .param("c", chatId)
                .query((rs, rn) -> new SqlLinkRepository.LinkRow(
                    rs.getLong("id"),
                    rs.getString("url"),
                    Optional.ofNullable(rs.getObject("last_checked_at", OffsetDateTime.class))
                        .map(OffsetDateTime::toInstant)
                        .orElse(null)))
                .list();
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }
}
