package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
public class AvroOutboxEventPublisher implements OutboxEventPublisher {

    private static final String AVRO_SCHEMA_PATH = "avro/link-update.avsc";

    private final KafkaTemplate<String, GenericRecord> avroKafkaTemplate;
    private final Schema schema;

    public AvroOutboxEventPublisher(KafkaTemplate<String, GenericRecord> avroKafkaTemplate) throws IOException {
        this.avroKafkaTemplate = avroKafkaTemplate;
        this.schema = loadSchema();
    }

    @Override
    public CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update) {
        return avroKafkaTemplate.send(topic, key, toGenericRecord(update)).thenApply(ignored -> null);
    }

    private GenericRecord toGenericRecord(LinkUpdate update) {
        GenericRecord avroRecord = new GenericData.Record(schema);
        avroRecord.put("id", update.id());
        avroRecord.put("url", update.url());
        avroRecord.put("description", update.description() == null ? "" : update.description());
        avroRecord.put("tgChatIds", update.tgChatIds());
        return avroRecord;
    }

    private Schema loadSchema() throws IOException {
        try (InputStream input = new ClassPathResource(AVRO_SCHEMA_PATH).getInputStream()) {
            return new Schema.Parser().parse(input);
        }
    }
}
