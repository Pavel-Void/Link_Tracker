package io.github.pavelvoid.linktracker.scrapper.repository.sql;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlLinkRepository {

    public record LinkRow(long id, String url, Instant lastCheckedAt) {}

    private final JdbcClient jdbc;

    @Value("${app.scheduler.interval:60000}")
    private long intervalMs;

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
        jdbc.sql("""
                    update links set last_checked_at = greatest(last_checked_at, :t),
                        next_check_at = now() + :delay * interval '1 millisecond',
                        check_failures = 0, check_lease_until = null
                    where id = :id
                    """)
                .param("delay", intervalMs)
                .param("t", time == null ? null : OffsetDateTime.ofInstant(time, ZoneOffset.UTC))
                .param("id", linkId)
                .update();
    }

    public List<LinkRow> findForCheck(int limit) {
        return jdbc.sql("""
            with due as (
                select l.id from links l
                where next_check_at <= now()
                and (check_lease_until is null or check_lease_until <= now())
                and exists (select 1 from subscriptions s where s.link_id = l.id)
                order by next_check_at, l.id
                limit :limit for update skip locked
            )
            update links l set check_lease_until = now() + interval '10 minutes'
            from due where l.id = due.id
            returning l.id, l.url, greatest(l.last_checked_at - interval '2 seconds', l.created_at) as last_checked_at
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

    public void postpone(long linkId) {
        jdbc.sql("""
            update links set check_failures = least(check_failures + 1, 6),
                next_check_at = now() + interval '30 seconds' * power(2, least(check_failures, 6)),
                check_lease_until = null
            where id = :id
            """).param("id", linkId).update();
    }

    public void resetBackoffIfUnsubscribed(long linkId) {
        jdbc.sql("""
            update links l set check_failures = 0, next_check_at = now()
            where l.id = :id and l.check_failures > 0
                and not exists (select 1 from subscriptions s where s.link_id = l.id)
            """).param("id", linkId).update();
    }

    public Map<String, Long> countActiveBySource() {
        return jdbc.sql("""
            select case lower(split_part(url, '/', 3))
                when 'github.com' then 'github.com'
                when 'stackoverflow.com' then 'stackoverflow.com'
                else 'other' end as source, count(*) as total
            from links l
            where exists (select 1 from subscriptions s where s.link_id = l.id)
            group by 1
            """).query((rs, row) -> Map.entry(rs.getString("source"), rs.getLong("total"))).list().stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public List<String> findAllUrls() {
        return jdbc.sql("select url from links").query(String.class).list();
    }
}
