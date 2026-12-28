package io.github.pavelvoid.linktracker.bot.service;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProcessedUpdatesStore {
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "if redis.call('get',KEYS[1]) == ARGV[1] then return redis.call('del',KEYS[1]) else return 0 end",
            Long.class);
    private static final DefaultRedisScript<Long> COMPLETE = new DefaultRedisScript<>(
            "if redis.call('get',KEYS[1]) == ARGV[1] then redis.call('set',KEYS[1], 'done', 'EX', ARGV[2]); return 1 else return 0 end",
            Long.class);
    private final StringRedisTemplate redis;

    // Legacy producers have no source ID. Do not retain the notification text in Redis keys.
    public static String eventKey(LinkUpdate update) {
        if (update.eventId() != null && !update.eventId().isBlank()) {
            return "event:" + update.eventId();
        }
        String material = update.id() + "\n" + update.url() + "\n" + update.description();
        return "legacy:" + UUID.nameUUIDFromBytes(material.getBytes(StandardCharsets.UTF_8));
    }

    public void deliver(String eventKey, long chat, int part, Runnable send) {
        String key = "bot:delivery:" + eventKey + ":" + chat + ":" + part;
        String lease = UUID.randomUUID().toString();
        var values = redis.opsForValue();
        if (!Boolean.TRUE.equals(values.setIfAbsent(key, lease, Duration.ofMinutes(2)))) {
            if ("done".equals(values.get(key))) return;
            throw new IllegalStateException("Delivery already in progress");
        }
        try {
            send.run();
            Long completed = redis.execute(
                    COMPLETE,
                    List.of(key),
                    lease,
                    Long.toString(Duration.ofDays(7).toSeconds()));
            if (!Long.valueOf(1).equals(completed)) {
                throw new IllegalStateException("Delivery lease expired before completion");
            }
        } catch (RuntimeException failure) {
            redis.execute(RELEASE, List.of(key), lease);
            throw failure;
        }
    }
}
