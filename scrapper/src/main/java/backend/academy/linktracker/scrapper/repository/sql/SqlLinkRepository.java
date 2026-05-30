package backend.academy.linktracker.scrapper.repository.sql;

import backend.academy.linktracker.scrapper.metrics.ScrapperMetrics;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlLinkRepository {

    public record LinkRow(long id, String url, Instant lastCheckedAt) {}

    private final JdbcClient jdbc;
    private final ScrapperMetrics metrics;

    public SqlLinkRepository(JdbcClient jdbc, ScrapperMetrics metrics) {
        this.jdbc = jdbc;
        this.metrics = metrics;
    }

    public long ensureLink(String url) {
        long start = System.currentTimeMillis();
        try {
            jdbc.sql("insert into links(url) values (:url) on conflict (url) do nothing")
                .param("url", url)
                .update();

            return jdbc.sql("select id from links where url = :url")
                .param("url", url)
                .query(Long.class)
                .single();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    public Optional<LinkRow> findByUrl(String url) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("select id, url, last_checked_at from links where url = :url")
                .param("url", url)
                .query((rs, rn) -> new LinkRow(
                    rs.getLong("id"),
                    rs.getString("url"),
                    Optional.ofNullable(rs.getObject("last_checked_at", OffsetDateTime.class))
                        .map(OffsetDateTime::toInstant)
                        .orElse(null)))
                .optional();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    public void updateLastChecked(long linkId, Instant time) {
        long start = System.currentTimeMillis();
        try {
            jdbc.sql("update links set last_checked_at = :t where id = :id")
                .param("t", time == null ? null : OffsetDateTime.ofInstant(time, ZoneOffset.UTC))
                .param("id", linkId)
                .update();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    public List<LinkRow> findForCheck(int limit) {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("""
                select id, url, last_checked_at
                from links
                order by last_checked_at nulls first, id
                limit :limit
                """)
                .param("limit", limit)
                .query((rs, rn) -> new LinkRow(
                    rs.getLong("id"),
                    rs.getString("url"),
                    Optional.ofNullable(rs.getObject("last_checked_at", OffsetDateTime.class))
                        .map(OffsetDateTime::toInstant)
                        .orElse(null)))
                .list();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    public List<String> findAllUrls() {
        long start = System.currentTimeMillis();
        try {
            return jdbc.sql("select url from links")
                .query(String.class)
                .list();
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }
}
