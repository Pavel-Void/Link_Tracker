package io.github.pavelvoid.linktracker.bot.service;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.service.exception.LinkUpdateValidationException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.generic.GenericRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "kafka", matchIfMissing = true)
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
public class AvroKafkaLinkUpdateConsumer {

    private final LinkUpdateProcessor linkUpdateProcessor;
    private final ProcessedUpdatesStore processedUpdatesStore;

    @KafkaListener(
            id = "avroLinkUpdatesListener",
            topics = "${app.kafka.topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "avroLinkUpdatesKafkaListenerContainerFactory")
    public void consume(@Payload(required = false) Object payload) {
        LinkUpdate update = toLinkUpdate(payload);
        if (!processedUpdatesStore.markProcessingStarted(update)) {
            log.atInfo()
                    .addKeyValue("event", "kafka_avro_update_skipped_duplicate")
                    .addKeyValue("updateId", update.id())
                    .log("Повторное Avro Kafka-сообщение пропущено");
            return;
        }
        try {
            linkUpdateProcessor.process(update);
        } catch (RuntimeException e) {
            processedUpdatesStore.forget(update);
            throw e;
        }
        log.atInfo()
                .addKeyValue("event", "kafka_avro_update_consumed")
                .addKeyValue("url", update.url())
                .addKeyValue("chats", update.tgChatIds())
                .log("Kafka Avro-сообщение обработано");
    }

    private LinkUpdate toLinkUpdate(Object payload) {
        if (payload == null) {
            throw new LinkUpdateValidationException("Пустое сообщение");
        }
        try {
            long id = toLong(field(payload, "id"));
            String url = toStringValue(field(payload, "url"));
            if (url == null) {
                throw new LinkUpdateValidationException("Поле url не может быть null");
            }

            Object descriptionValue = field(payload, "description");
            String description = descriptionValue == null ? null : toStringValue(descriptionValue);

            Object authorValue = field(payload, "author");
            String author = authorValue == null ? null : toStringValue(authorValue);

            Object priorityValue = field(payload, "priority");
            String priority = priorityValue == null ? null : toStringValue(priorityValue);

            List<Long> chatIds = toLongList(field(payload, "tgChatIds"));

            return new LinkUpdate(id, url, description, author, chatIds, priority);
        } catch (RuntimeException e) {
            throw new LinkUpdateValidationException("Невалидное Avro-сообщение: " + e.getMessage());
        } catch (Exception e) {
            throw new LinkUpdateValidationException("Ошибка чтения Avro-сообщения: " + e.getMessage());
        }
    }

    private Object field(Object payload, String name) throws ReflectiveOperationException {
        if (payload instanceof GenericRecord avroRecord) {
            if (avroRecord.getSchema() != null && avroRecord.getSchema().getField(name) == null) {
                return null;
            }
            return avroRecord.get(name);
        }
        Method getMethod = payload.getClass().getMethod("get", String.class);
        return getMethod.invoke(payload, name);
    }

    private static String toStringValue(Object value) {
        return value == null ? null : value.toString();
    }

    private static long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw new LinkUpdateValidationException("Поле " + "id" + " должно быть числом");
    }

    private static List<Long> toLongList(Object value) {
        return switch (value) {
            case null -> throw new LinkUpdateValidationException("Поле tgChatIds пустое");
            case Collection<?> collection -> mapToLongs(collection);
            case Iterable<?> iterable -> {
                List<Object> items = new ArrayList<>();
                for (Object item : iterable) {
                    items.add(item);
                }
                yield mapToLongs(items);
            }
            default -> throw new LinkUpdateValidationException("Поле tgChatIds должно быть массивом или коллекцией");
        };
    }

    private static List<Long> mapToLongs(Collection<?> values) {
        List<Long> result = new ArrayList<>(values.size());
        for (Object item : values) {
            if (item instanceof Number number) {
                result.add(number.longValue());
            } else {
                throw new LinkUpdateValidationException("tgChatIds должен содержать числа");
            }
        }
        return result;
    }
}
