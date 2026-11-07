package io.github.pavelvoid.linktracker.ai.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.ai.AiAgentApplication;
import io.github.pavelvoid.linktracker.ai.TestcontainersConfiguration;
import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.shaded.org.awaitility.Awaitility;

@SpringBootTest(
        classes = AiAgentApplication.class,
        properties = {
            "app.kafka.raw-topic=link.raw-updates",
            "app.kafka.processed-topic=link.processed-updates",
            "app.kafka.group-id=ai-agent-it",
            "app.kafka.partitions=1",
            "app.kafka.replication-factor=1",
            "ai-agent.filtering.stop-words[0]=spam",
            "ai-agent.filtering.excluded-authors=",
            "ai-agent.filtering.min-length=0",
            "ai-agent.summarization.threshold=1000",
            "ai-agent.summarization.provider=stub",
            "ai-agent.prioritization.high-keywords[0]=valid",
            "ai-agent.prioritization.low-keywords[0]=minor",
            "ai-agent.grouping.window-ms=0"
        })
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class KafkaRawUpdatesIntegrationTest {

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", TestcontainersConfiguration.KAFKA::getBootstrapServers);
    }

    @BeforeAll
    static void startKafka() {
        if (!TestcontainersConfiguration.KAFKA.isRunning()) {
            TestcontainersConfiguration.KAFKA.start();
        }
    }

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private KafkaConsumer<String, String> consumer;

    @AfterEach
    void tearDown() {
        if (consumer != null) {
            consumer.close();
        }
    }

    @Test
    @Timeout(30)
    void tc11_shouldProcessValidMessage() throws Exception {
        initConsumer();

        RawLinkUpdate raw = new RawLinkUpdate(1L, "url", "valid text", "user", List.of(1L, 2L));
        kafkaTemplate.send("link.raw-updates", "1", objectMapper.writeValueAsString(raw));

        ConsumerRecord<String, String> record = pollOne();
        ProcessedLinkUpdate processed = objectMapper.readValue(record.value(), ProcessedLinkUpdate.class);

        assertThat(processed.id()).isEqualTo(1L);
        assertThat(processed.description()).isEqualTo("valid text");
        assertThat(processed.tgChatIds()).containsExactly(1L, 2L);
        assertThat(processed.priority()).isEqualTo("HIGH");
    }

    @Test
    @Timeout(30)
    void tc12_shouldNotCrashOnInvalidMessage(CapturedOutput output) throws Exception {
        initConsumer();

        kafkaTemplate.send("link.raw-updates", "bad", "{not-a-json");

        RawLinkUpdate raw = new RawLinkUpdate(2L, "url", "ok text", "user", List.of(1L));
        kafkaTemplate.send("link.raw-updates", "2", objectMapper.writeValueAsString(raw));

        ConsumerRecord<String, String> record = pollOne();
        ProcessedLinkUpdate processed = objectMapper.readValue(record.value(), ProcessedLinkUpdate.class);

        assertThat(processed.id()).isEqualTo(2L);
        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(output.getAll())
                .contains("Ошибка десериализации сообщения"));
    }

    private void initConsumer() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, TestcontainersConfiguration.KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-consumer");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        consumer = new KafkaConsumer<>(props);
        consumer.subscribe(List.of("link.processed-updates"));
    }

    private ConsumerRecord<String, String> pollOne() {
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                return record;
            }
        }
        throw new AssertionError("No records received from link.processed-updates");
    }
}
