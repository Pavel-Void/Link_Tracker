package io.github.pavelvoid.linktracker.scrapper.repository.sql;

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

    public SqlLinkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long ensureLink(String url) {
        jdbc.sql("insert into links(url) values (:url) on conflict (url) do nothing")
                .param("url", url)
                .update();

        return jdbc.sql("select id from links where url = :url")
                .param("url", url)
                .query(Long.class)
                .single();
    }

    public Optional<LinkRow> findByUrl(String url) {
        return jdbc.sql("select id, url, last_checked_at from links where url = :url")
                .param("url", url)
                .query((rs, rn) -> new LinkRow(
                        rs.getLong("id"),
                        rs.getString("url"),
                        Optional.ofNullable(rs.getObject("last_checked_at", OffsetDateTime.class))
                                .map(OffsetDateTime::toInstant)
                                .orElse(null)))
                .optional();
    }

    public void updateLastChecked(long linkId, Instant time) {
        jdbc.sql("update links set last_checked_at = :t where id = :id")
                .param("t", time == null ? null : OffsetDateTime.ofInstant(time, ZoneOffset.UTC))
                .param("id", linkId)
                .update();
    }

    public List<LinkRow> findForCheck(int limit) {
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
    }

    public List<String> findAllUrls() {
        return jdbc.sql("select url from links").query(String.class).list();
    }
}
