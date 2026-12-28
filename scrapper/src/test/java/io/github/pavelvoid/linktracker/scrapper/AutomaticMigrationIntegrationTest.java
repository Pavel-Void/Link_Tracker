package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@TestPropertySource(
        properties = {
            "spring.liquibase.enabled=true",
            "app.github.base-url=http://127.0.0.1:1",
            "app.stackoverflow.base-url=http://127.0.0.1:1"
        })
class AutomaticMigrationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.1.1"));

    @Container
    static GenericContainer<?> valkey =
            new GenericContainer<>(DockerImageName.parse("valkey/valkey:7.2.5")).withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.data.redis.host", valkey::getHost);
        registry.add("spring.data.redis.port", () -> valkey.getMappedPort(6379));
        registry.add("app.notifications.transport", () -> "kafka");
        registry.add("app.kafka.notifications.replication-factor", () -> 1);
    }

    @Autowired
    private JdbcClient jdbc;

    @Test
    void applicationAppliesMigrations() {
        assertThat(jdbc.sql("select count(*) from databasechangelog")
                        .query(Long.class)
                        .single())
                .isGreaterThanOrEqualTo(4L);
        assertThat(jdbc.sql("select count(*) from chats").query(Long.class).single())
                .isZero();
    }
}
