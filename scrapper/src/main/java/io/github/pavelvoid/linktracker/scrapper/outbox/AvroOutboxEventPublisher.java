package io.github.pavelvoid.linktracker.scrapper.outbox;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import java.util.concurrent.CompletableFuture;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
public class AvroOutboxEventPublisher implements OutboxEventPublisher {

    private final KafkaTemplate<String, GenericRecord> avroKafkaTemplate;
    private final Schema schema;
    private final ScrapperMetrics metrics;

    public AvroOutboxEventPublisher(
            KafkaTemplate<String, GenericRecord> avroKafkaTemplate,
            @Qualifier("linkUpdateAvroSchema") Schema schema,
            ScrapperMetrics metrics) {
        this.avroKafkaTemplate = avroKafkaTemplate;
        this.schema = schema;
        this.metrics = metrics;
    }

    @Override
    public CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update) {
        long start = System.currentTimeMillis();
        return avroKafkaTemplate
                .send(topic, key, toGenericRecord(update))
                .thenAccept(ignored -> {})
                .whenComplete((ignored, ex) ->
                        metrics.recordRequestDuration("external_source", "kafka", System.currentTimeMillis() - start));
    }

    private GenericRecord toGenericRecord(LinkUpdate update) {
        GenericRecord avroRecord = new GenericData.Record(schema);
        avroRecord.put("id", update.id());
        avroRecord.put("url", update.url());
        avroRecord.put("description", update.description() == null ? "" : update.description());
        avroRecord.put("tgChatIds", update.tgChatIds());
        avroRecord.put("author", update.author());
        avroRecord.put("eventId", update.eventId());
        return avroRecord;
    }
}
