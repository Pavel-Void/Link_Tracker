package io.github.pavelvoid.linktracker.bot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pengrad.telegrambot.TelegramBot;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.outbox.JsonOutboxEventPublisher;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventRepository;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxRelayScheduler;
import io.github.pavelvoid.linktracker.scrapper.properties.KafkaNotificationProperties;
import io.github.pavelvoid.linktracker.scrapper.properties.OutboxProperties;
import io.github.pavelvoid.linktracker.scrapper.sender.KafkaMessageSender;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ScrapperOutboxKafkaBotIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String TOPIC = "link-updates-outbox-" + java.util.UUID.randomUUID();
    private static final String DLQ_TOPIC = "link-updates-outbox-dlq-" + java.util.UUID.randomUUID();
    private static final String GROUP_ID = "bot-scrapper-outbox-it-" + java.util.UUID.randomUUID();

    @Autowired
    private KafkaContainer kafka;

    @Autowired
    private PostgreSQLContainer postgres;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", TestcontainersConfiguration.KAFKA::getBootstrapServers);
        registry.add("app.notifications.transport", () -> "kafka");
        registry.add("app.kafka.topic", () -> TOPIC);
        registry.add("app.kafka.dlq-topic", () -> DLQ_TOPIC);
        registry.add("app.kafka.group-id", () -> GROUP_ID);
        registry.add("app.kafka.partitions", () -> 1);
        registry.add("app.kafka.replication-factor", () -> 1);
        registry.add("app.kafka.max-attempts", () -> 3);
        registry.add("app.kafka.retry-backoff-ms", () -> 100);
        registry.add("app.kafka.serialization-format", () -> "json");
        registry.add("app.telegram.url", () -> "http://localhost/bot");
        registry.add("app.telegram.token", () -> "test-token");
        registry.add("app.telegram.polling-enabled", () -> false);
        registry.add("app.scrapper.base-url", () -> "http://localhost:8081");
        registry.add("spring.liquibase.enabled", () -> "false");
    }

    @MockitoBean
    private TelegramBot telegramBot;

    private KafkaTemplate<String, LinkUpdate> scrapperKafkaTemplate;
    private KafkaMessageSender scrapperKafkaMessageSender;
    private OutboxRelayScheduler outboxRelayScheduler;

    @BeforeEach
    void setUp() {
        reset(telegramBot);
        var success = org.mockito.Mockito.mock(com.pengrad.telegrambot.response.SendResponse.class);
        when(success.isOk()).thenReturn(true);
        org.mockito.Mockito.doReturn(success).when(telegramBot).execute(any());

        JdbcClient jdbcClient = JdbcClient.create(dataSource());
        createOutboxTable(jdbcClient);
        cleanOutboxTable(jdbcClient);

        KafkaNotificationProperties kafkaProperties = new KafkaNotificationProperties();
        kafkaProperties.setTopic(TOPIC);
        kafkaProperties.setPartitions(1);
        kafkaProperties.setReplicationFactor((short) 1);

        OutboxProperties outboxProperties = new OutboxProperties();
        outboxProperties.setBatchSize(10);
        outboxProperties.setMaxAttempts(3);
        outboxProperties.setRetryBackoffMs(100);
        outboxProperties.setRequeueInProgressAfterSeconds(30);

        ScrapperMetrics metrics = Mockito.mock(ScrapperMetrics.class);

        OutboxEventRepository outboxRepository = new OutboxEventRepository(jdbcClient);
        scrapperKafkaTemplate = scrapperKafkaTemplate();

        scrapperKafkaMessageSender = new KafkaMessageSender(outboxRepository, kafkaProperties, OBJECT_MAPPER, metrics);
        outboxRelayScheduler = new OutboxRelayScheduler(
                outboxRepository,
                new JsonOutboxEventPublisher(scrapperKafkaTemplate, metrics),
                outboxProperties,
                OBJECT_MAPPER,
                metrics);
    }

    @AfterEach
    void tearDown() {
        if (scrapperKafkaTemplate != null) {
            scrapperKafkaTemplate.destroy();
        }
    }

    @Test
    void scrapperOutboxKafkaBot_happyPath_deliversNotification() {
        LinkUpdate update = new LinkUpdate(
                System.nanoTime(),
                "https://github.com/acme/outbox-repo",
                "new commit from scrapper outbox",
                "author",
                List.of(12345L));

        scrapperKafkaMessageSender.send(update);
        outboxRelayScheduler.publishPendingEvents();
        scrapperKafkaTemplate.flush();

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> verify(telegramBot, atLeastOnce())
                .execute(any()));
    }

    private KafkaTemplate<String, LinkUpdate> scrapperKafkaTemplate() {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, LinkUpdateSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");

        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(config));
    }

    private static void createOutboxTable(JdbcClient jdbcClient) {
        jdbcClient.sql("""
                create table if not exists notification_outbox
                (
                    id              bigserial primary key,
                    topic           text        not null,
                    message_key     text        not null,
                    payload         text        not null,
                    status          text        not null default 'PENDING',
                    attempts        integer     not null default 0,
                    next_attempt_at timestamptz not null default now(),
                    last_error      text,
                    created_at      timestamptz not null default now(),
                    updated_at      timestamptz not null default now(),
                    sent_at         timestamptz,
                    constraint chk_notification_outbox_status
                        check (status in ('PENDING', 'IN_PROGRESS', 'SENT', 'DEAD'))
                )
                """).update();

        jdbcClient.sql("""
                create index if not exists idx_outbox_status_next_attempt
                    on notification_outbox (status, next_attempt_at)
                """).update();
    }

    private static void cleanOutboxTable(JdbcClient jdbcClient) {
        jdbcClient.sql("truncate table notification_outbox restart identity").update();
    }

    private DriverManagerDataSource dataSource() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUsername(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        return dataSource;
    }

    public static class LinkUpdateSerializer implements Serializer<LinkUpdate> {

        @Override
        public byte[] serialize(String topic, LinkUpdate data) {
            if (data == null) {
                return null;
            }
            try {
                return OBJECT_MAPPER.writeValueAsBytes(data);
            } catch (Exception e) {
                throw new IllegalStateException("Не удалось сериализовать LinkUpdate", e);
            }
        }
    }
}
