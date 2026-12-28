package io.github.pavelvoid.linktracker.scrapper.outbox;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OutboxEventRepository {

    public record OutboxEvent(
            long id, String topic, String messageKey, String payload, int attempts, OffsetDateTime leaseAt) {}

    private final JdbcClient jdbc;

    public void enqueue(String topic, String key, String payload) {
        jdbc.sql("""
                insert into notification_outbox(topic, message_key, payload)
                values (:topic, :key, :payload)
                """)
                .param("topic", topic)
                .param("key", key)
                .param("payload", payload)
                .update();
    }

    public void requeueStuckInProgress(Duration timeout) {
        OffsetDateTime staleBorder = OffsetDateTime.ofInstant(Instant.now().minus(timeout), ZoneOffset.UTC);
        jdbc.sql("""
            update notification_outbox
            set status = 'PENDING',
                next_attempt_at = now(),
                updated_at = now()
            where status = 'IN_PROGRESS'
              and updated_at < :staleBorder
            """).param("staleBorder", staleBorder).update();
    }

    public List<OutboxEvent> claimPendingBatch(int limit) {
        return jdbc.sql("""
                with claimed as (
                    select id
                    from notification_outbox
                    where status = 'PENDING'
                      and next_attempt_at <= now()
                    order by id
                    for update skip locked
                    limit :limit
                )
                update notification_outbox o
                set status = 'IN_PROGRESS',
                    updated_at = now()
                from claimed
                where o.id = claimed.id
                returning o.id, o.topic, o.message_key, o.payload, o.attempts, o.updated_at as lease_at
                """)
                .param("limit", limit)
                .query((rs, ignored) -> new OutboxEvent(
                        rs.getLong("id"),
                        rs.getString("topic"),
                        rs.getString("message_key"),
                        rs.getString("payload"),
                        rs.getInt("attempts"),
                        rs.getObject("lease_at", OffsetDateTime.class)))
                .list();
    }

    public int deleteExpiredSent(int days) {
        if (days < 1) return 0;
        return jdbc.sql("""
            delete from notification_outbox where id in (
                select id from notification_outbox
                where status = 'SENT' and sent_at < now() - :days * interval '1 day'
                order by sent_at limit 10000 for update skip locked
            )
            """).param("days", days).update();
    }

    public int markSent(long id, OffsetDateTime leaseAt) {
        return jdbc.sql("""
                update notification_outbox
                set status = 'SENT',
                    sent_at = now(),
                    updated_at = now()
                where id = :id and status = 'IN_PROGRESS' and updated_at = :leaseAt
                """).param("id", id).param("leaseAt", leaseAt).update();
    }

    public int markRetry(long id, OffsetDateTime leaseAt, int attempts, Instant nextAttemptAt, String error) {
        return jdbc.sql("""
                update notification_outbox
                set status = 'PENDING',
                    attempts = :attempts,
                    next_attempt_at = :nextAttemptAt,
                    last_error = :error,
                    updated_at = now()
                where id = :id and status = 'IN_PROGRESS' and updated_at = :leaseAt
                """)
                .param("id", id)
                .param("leaseAt", leaseAt)
                .param("attempts", attempts)
                .param("nextAttemptAt", OffsetDateTime.ofInstant(nextAttemptAt, ZoneOffset.UTC))
                .param("error", error)
                .update();
    }

    public int markDead(long id, OffsetDateTime leaseAt, int attempts, String error) {
        return jdbc.sql("""
                update notification_outbox
                set status = 'DEAD',
                    attempts = :attempts,
                    last_error = :error,
                    updated_at = now()
                where id = :id and status = 'IN_PROGRESS' and updated_at = :leaseAt
                """)
                .param("id", id)
                .param("leaseAt", leaseAt)
                .param("attempts", attempts)
                .param("error", error)
                .update();
    }
}
