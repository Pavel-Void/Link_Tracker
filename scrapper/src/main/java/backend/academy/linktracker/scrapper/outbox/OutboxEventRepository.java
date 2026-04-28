package backend.academy.linktracker.scrapper.outbox;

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

    public record OutboxEvent(long id, String topic, String messageKey, String payload, int attempts) {}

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

    public int requeueStuckInProgress(Duration timeout) {
        OffsetDateTime staleBorder = OffsetDateTime.ofInstant(Instant.now().minus(timeout), ZoneOffset.UTC);
        return jdbc.sql("""
                update notification_outbox
                set status = 'PENDING',
                    next_attempt_at = now(),
                    updated_at = now()
                where status = 'IN_PROGRESS'
                  and updated_at < :staleBorder
                """)
                .param("staleBorder", staleBorder)
                .update();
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
                returning o.id, o.topic, o.message_key, o.payload, o.attempts
                """)
                .param("limit", limit)
                .query((rs, rn) -> new OutboxEvent(
                        rs.getLong("id"),
                        rs.getString("topic"),
                        rs.getString("message_key"),
                        rs.getString("payload"),
                        rs.getInt("attempts")))
                .list();
    }

    public void markSent(long id) {
        jdbc.sql("""
                update notification_outbox
                set status = 'SENT',
                    sent_at = now(),
                    updated_at = now()
                where id = :id
                """)
                .param("id", id)
                .update();
    }

    public void markRetry(long id, int attempts, Instant nextAttemptAt, String error) {
        jdbc.sql("""
                update notification_outbox
                set status = 'PENDING',
                    attempts = :attempts,
                    next_attempt_at = :nextAttemptAt,
                    last_error = :error,
                    updated_at = now()
                where id = :id
                """)
                .param("id", id)
                .param("attempts", attempts)
                .param("nextAttemptAt", OffsetDateTime.ofInstant(nextAttemptAt, ZoneOffset.UTC))
                .param("error", error)
                .update();
    }

    public void markDead(long id, int attempts, String error) {
        jdbc.sql("""
                update notification_outbox
                set status = 'DEAD',
                    attempts = :attempts,
                    last_error = :error,
                    updated_at = now()
                where id = :id
                """)
                .param("id", id)
                .param("attempts", attempts)
                .param("error", error)
                .update();
    }
}
