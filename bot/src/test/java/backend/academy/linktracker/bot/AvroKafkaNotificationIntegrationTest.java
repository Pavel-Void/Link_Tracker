package backend.academy.linktracker.bot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import com.pengrad.telegrambot.TelegramBot;
import io.confluent.kafka.serializers.KafkaAvroSerializer;
import java.io.InputStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.AbstractMessageListenerContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(properties = {"app.notifications.transport=kafka", "app.kafka.serialization-format=avro"})
@Import(TestcontainersConfiguration.class)
class AvroKafkaNotificationIntegrationTest {

    private static final String TOPIC = "link-updates-avro-" + UUID.randomUUID();
    private static final String DLQ_TOPIC = "link-updates-dlq-avro-" + UUID.randomUUID();
    private static final String MOCK_SCHEMA_REGISTRY_URL = "mock://avro-kafka-notification-it";

    @Autowired
    private KafkaContainer kafka;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", TestcontainersConfiguration.KAFKA::getBootstrapServers);
        registry.add("app.kafka.topic", () -> TOPIC);
        registry.add("app.kafka.dlq-topic", () -> DLQ_TOPIC);
        registry.add("app.kafka.group-id", () -> "bot-avro-it-" + UUID.randomUUID());
        registry.add("app.kafka.partitions", () -> 1);
        registry.add("app.kafka.replication-factor", () -> 1);
        registry.add("app.kafka.max-attempts", () -> 3);
        registry.add("app.kafka.retry-backoff-ms", () -> 100);
        registry.add("app.kafka.schema-registry-url", () -> MOCK_SCHEMA_REGISTRY_URL);
        registry.add("app.telegram.url", () -> "http://localhost/bot");
        registry.add("app.telegram.token", () -> "test-token");
        registry.add("app.telegram.polling-enabled", () -> false);
        registry.add("app.scrapper.base-url", () -> "http://localhost:8081");
    }

    @MockitoBean
    private TelegramBot telegramBot;

    @BeforeEach
    void setUp() {
        reset(telegramBot);
        when(telegramBot.execute(any())).thenReturn(null);
    }

    @Test
    void avroKafkaBot_happyPath_deliversNotification() throws Exception {
        awaitListenerAssignment();

        LinkUpdate update = new LinkUpdate(
                System.nanoTime(), "https://github.com/acme/avro-repo", "new avro event", List.of(100L, 200L));

        KafkaTemplate<String, GenericRecord> template = avroKafkaTemplate();
        template.send(TOPIC, update.id().toString(), toGenericRecord(update)).get();
        template.flush();

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> verify(telegramBot)
                .execute(any()));
    }

    private void awaitListenerAssignment() {
        if (kafkaListenerEndpointRegistry == null) {
            return;
        }
        var container = kafkaListenerEndpointRegistry.getListenerContainer("avroLinkUpdatesListener");
        if (container instanceof AbstractMessageListenerContainer<?, ?> listenerContainer) {
            Awaitility.await()
                    .atMost(Duration.ofSeconds(10))
                    .until(() -> listenerContainer.getAssignedPartitions() != null
                            && !listenerContainer.getAssignedPartitions().isEmpty());
        }
    }

    private KafkaTemplate<String, GenericRecord> avroKafkaTemplate() {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, KafkaAvroSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put("schema.registry.url", MOCK_SCHEMA_REGISTRY_URL);
        config.put("auto.register.schemas", true);

        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
    }

    private static GenericRecord toGenericRecord(LinkUpdate update) throws Exception {
        Schema schema = loadSchema();

        GenericRecord recordValue = new GenericData.Record(schema);
        recordValue.put("id", update.id());
        recordValue.put("url", update.url());
        recordValue.put("description", update.description());
        recordValue.put("tgChatIds", update.tgChatIds());
        return recordValue;
    }

    private static Schema loadSchema() throws Exception {
        try (InputStream inputStream = new ClassPathResource("avro/link-update.avsc").getInputStream()) {
            return new Schema.Parser().parse(inputStream);
        }
    }
}
