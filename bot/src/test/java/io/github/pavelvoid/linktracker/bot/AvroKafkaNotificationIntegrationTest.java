package io.github.pavelvoid.linktracker.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pengrad.telegrambot.TelegramBot;
import io.confluent.kafka.serializers.KafkaAvroSerializer;
import io.github.pavelvoid.linktracker.bot.properties.BotKafkaProperties;
import io.github.pavelvoid.linktracker.bot.service.AvroKafkaLinkUpdateConsumer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.StreamSupport;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AvroKafkaNotificationIntegrationTest {

    private static final String TOPIC = "link-updates-avro-" + UUID.randomUUID();
    private static final String DLQ_TOPIC = "link-updates-avro-dlq-" + UUID.randomUUID();
    private static final String GROUP_ID = "bot-avro-it-" + UUID.randomUUID();
    private static final String SCHEMA_REGISTRY_URL = "mock://bot-avro-it";

    @Autowired
    private KafkaContainer kafka;

    @Autowired
    private BotKafkaProperties kafkaProperties;

    @Autowired
    private AvroKafkaLinkUpdateConsumer avroKafkaLinkUpdateConsumer;

    @MockitoBean
    private TelegramBot telegramBot;

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", TestcontainersConfiguration.KAFKA::getBootstrapServers);
        registry.add("app.notifications.transport", () -> "kafka");
        registry.add("app.kafka.serialization-format", () -> "avro");
        registry.add("app.kafka.schema-registry-url", () -> SCHEMA_REGISTRY_URL);
        registry.add("app.kafka.topic", () -> TOPIC);
        registry.add("app.kafka.dlq-topic", () -> DLQ_TOPIC);
        registry.add("app.kafka.group-id", () -> GROUP_ID);
        registry.add("app.kafka.partitions", () -> 1);
        registry.add("app.kafka.replication-factor", () -> 1);
        registry.add("app.kafka.max-attempts", () -> 3);
        registry.add("app.kafka.retry-backoff-ms", () -> 100);
        registry.add("app.telegram.polling-enabled", () -> false);
    }

    @BeforeEach
    void setUp() {
        reset(telegramBot);
        var success = org.mockito.Mockito.mock(com.pengrad.telegrambot.response.SendResponse.class);
        when(success.isOk()).thenReturn(true);
        org.mockito.Mockito.doReturn(success).when(telegramBot).execute(any());
    }

    @Test
    void duplicateEventId_isProcessedOnlyOnce() throws Exception {
        long id = System.nanoTime();
        GenericRecord update = buildRecord(id, List.of(111L));
        avroKafkaLinkUpdateConsumer.consume(update);
        avroKafkaLinkUpdateConsumer.consume(update);

        verify(telegramBot).execute(any());
    }

    @Test
    void deserializationError_goesToDlq() {
        String key = UUID.randomUUID().toString();
        sendRawBytes(key, "not-avro".getBytes(StandardCharsets.UTF_8));

        ConsumerRecord<String, byte[]> dlqRecord = awaitDlqRecord(key);
        assertThat(new String(dlqRecord.value(), StandardCharsets.UTF_8)).isEqualTo("null");
        verify(telegramBot, never()).execute(any());
    }

    @Test
    void validationError_goesToDlqWithoutRetries() throws Exception {
        long id = System.nanoTime();
        GenericRecord invalid = buildRecord(id, List.of());

        sendAvro(Long.toString(id), invalid);

        ConsumerRecord<String, byte[]> dlqRecord = awaitDlqRecord(Long.toString(id));
        assertThat(new String(dlqRecord.value(), StandardCharsets.UTF_8)).contains("\"tgChatIds\": []");
        verify(telegramBot, never()).execute(any());
    }

    private void sendAvro(String key, GenericRecord payload) {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, KafkaAvroSerializer.class.getName());
        props.put("schema.registry.url", SCHEMA_REGISTRY_URL);

        try (KafkaProducer<String, GenericRecord> producer = new KafkaProducer<>(props)) {
            producer.send(new ProducerRecord<>(kafkaProperties.getTopic(), key, payload));
            producer.flush();
        }
    }

    private void sendRawBytes(String key, byte[] payload) {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());

        try (KafkaProducer<String, byte[]> producer = new KafkaProducer<>(props)) {
            producer.send(new ProducerRecord<>(kafkaProperties.getTopic(), key, payload));
            producer.flush();
        }
    }

    private ConsumerRecord<String, byte[]> awaitDlqRecord(String key) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlq-reader-avro-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());

        try (KafkaConsumer<String, byte[]> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(kafkaProperties.getDlqTopic()));
            AtomicReference<ConsumerRecord<String, byte[]>> found = new AtomicReference<>();
            Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                var records = consumer.poll(Duration.ofMillis(500));
                var foundRecord = StreamSupport.stream(
                                records.records(kafkaProperties.getDlqTopic()).spliterator(), false)
                        .filter(r -> key.equals(r.key()))
                        .findFirst();
                assertThat(foundRecord).isPresent();
                found.set(foundRecord.orElseThrow());
            });
            return found.get();
        }
    }

    private GenericRecord buildRecord(long id, List<Long> chatIds) throws IOException {
        Schema schema;
        try (var input = new ClassPathResource("avro/link-update.avsc").getInputStream()) {
            schema = new Schema.Parser().parse(input);
        }
        GenericRecord avroRecord = new GenericData.Record(schema);
        avroRecord.put("id", id);
        avroRecord.put("url", "https://github.com/acme/repo");
        avroRecord.put("description", "new commit");
        avroRecord.put("tgChatIds", chatIds);
        return avroRecord;
    }
}
