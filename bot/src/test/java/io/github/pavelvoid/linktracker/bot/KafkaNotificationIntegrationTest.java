package io.github.pavelvoid.linktracker.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pengrad.telegrambot.TelegramBot;
import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.properties.BotKafkaProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.StreamSupport;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class KafkaNotificationIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private KafkaContainer kafka;

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", TestcontainersConfiguration.KAFKA::getBootstrapServers);
        registry.add("app.notifications.transport", () -> "kafka");
        registry.add("app.kafka.partitions", () -> 1);
        registry.add("app.kafka.replication-factor", () -> 1);
        registry.add("app.kafka.max-attempts", () -> 3);
        registry.add("app.kafka.retry-backoff-ms", () -> 100);
        registry.add("app.telegram.polling-enabled", () -> false);
    }

    @Autowired
    private KafkaTemplate<String, LinkUpdate> kafkaTemplate;

    @Autowired
    private BotKafkaProperties kafkaProperties;

    @MockitoBean
    private TelegramBot telegramBot;

    @BeforeEach
    void setUp() {
        reset(telegramBot);
        var success = org.mockito.Mockito.mock(com.pengrad.telegrambot.response.SendResponse.class);
        when(success.isOk()).thenReturn(true);
        org.mockito.Mockito.doReturn(success).when(telegramBot).execute(any());
    }

    @Test
    void scrapperKafkaBot_happyPath_deliversNotification() {
        long id = System.nanoTime();
        LinkUpdate update =
                new LinkUpdate(id, "https://github.com/acme/repo", "new commit", "author", List.of(111L), "HIGH");

        kafkaTemplate.send(kafkaProperties.getTopic(), Long.toString(id), update);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> verify(telegramBot)
                .execute(any()));
    }

    @Test
    void scrapperDtoKafkaBot_happyPath_deliversNotification() throws Exception {
        long id = System.nanoTime();
        var scrapperUpdate = new io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate(
                id, "https://github.com/acme/scrapper-repo", "new release", "author", List.of(222L));

        String payload = OBJECT_MAPPER.writeValueAsString(scrapperUpdate);
        sendRawMessage(Long.toString(id), payload);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> verify(telegramBot)
                .execute(any()));
    }

    @Autowired
    private io.github.pavelvoid.linktracker.bot.service.LinkUpdateNotificationService notifications;

    @Test
    void retriesOnlyRecipientsWithoutConfirmedDelivery() {
        var success = org.mockito.Mockito.mock(com.pengrad.telegrambot.response.SendResponse.class);
        when(success.isOk()).thenReturn(true);
        var unavailable = org.mockito.Mockito.mock(com.pengrad.telegrambot.response.SendResponse.class);
        when(unavailable.errorCode()).thenReturn(503);
        org.mockito.Mockito.doReturn(success, unavailable, success)
                .when(telegramBot)
                .execute(any());
        String id = java.util.UUID.randomUUID().toString();
        var update = new LinkUpdate(1L, "https://github.com/acme/repo", "same", null, List.of(1L, 2L), null, id);
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> notifications.dispatch(update));
        notifications.dispatch(update);
        notifications.dispatch(update);
        verify(telegramBot, org.mockito.Mockito.times(3)).execute(any());
        notifications.dispatch(new LinkUpdate(1L, update.url(), "same", null, List.of(1L), null, id + "-other"));
        verify(telegramBot, org.mockito.Mockito.times(4)).execute(any());
    }

    @Test
    void processingError_retriesAndSendsToDlq() {
        long id = System.nanoTime();
        LinkUpdate update =
                new LinkUpdate(id, "https://github.com/acme/fail", "broken", "author", List.of(333L), "HIGH");
        when(telegramBot.execute(any())).thenThrow(new RuntimeException("telegram unavailable"));

        kafkaTemplate.send(kafkaProperties.getTopic(), Long.toString(id), update);

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> verify(
                        telegramBot, atLeast(kafkaProperties.getMaxAttempts()))
                .execute(any()));

        ConsumerRecord<String, byte[]> dlqRecord = awaitDlqRecord(Long.toString(id));
        assertThat(new String(dlqRecord.value(), StandardCharsets.UTF_8)).contains("\"id\":" + id);
    }

    @Test
    void deserializationError_goesDirectlyToDlq() {
        String key = UUID.randomUUID().toString();
        sendRawMessage(key, "not-a-json");

        ConsumerRecord<String, byte[]> dlqRecord = awaitDlqRecord(key);
        String dlqBody = new String(dlqRecord.value(), StandardCharsets.UTF_8);
        String decoded = decodeIfBase64JsonString(dlqBody);
        assertThat(decoded).contains("not-a-json");
        verify(telegramBot, never()).execute(any());
    }

    @Test
    void validationError_goesDirectlyToDlq() {
        long id = System.nanoTime();
        LinkUpdate invalid = new LinkUpdate(id, "https://github.com/acme/repo", "invalid", "author", List.of(), "HIGH");

        kafkaTemplate.send(kafkaProperties.getTopic(), Long.toString(id), invalid);

        ConsumerRecord<String, byte[]> dlqRecord = awaitDlqRecord(Long.toString(id));
        assertThat(new String(dlqRecord.value(), StandardCharsets.UTF_8)).contains("\"tgChatIds\":[]");
        verify(telegramBot, never()).execute(any());
    }

    private static String decodeIfBase64JsonString(String body) {
        String trimmed = body.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            String base64 = trimmed.substring(1, trimmed.length() - 1);
            try {
                return new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
                return body;
            }
        }
        return body;
    }

    private void sendRawMessage(String key, String payload) {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(props)) {
            producer.send(new ProducerRecord<>(kafkaProperties.getTopic(), key, payload));
            producer.flush();
        }
    }

    private ConsumerRecord<String, byte[]> awaitDlqRecord(String key) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlq-reader-" + UUID.randomUUID());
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
}
