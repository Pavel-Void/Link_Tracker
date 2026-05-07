package backend.academy.linktracker.scrapper;

import java.sql.DriverManager;
import java.sql.Statement;
import liquibase.Liquibase;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("link_tracker")
            .withUsername("link_tracker")
            .withPassword("link_tracker");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.1.1"));

    @Container
    @SuppressWarnings("resource")
    static GenericContainer<?> valkey =
            new GenericContainer<>(DockerImageName.parse("valkey/valkey:7.2.5")).withExposedPorts(6379);

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
        r.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        r.add("app.database.access-type", () -> "SQL");
        r.add("spring.data.redis.host", valkey::getHost);
        r.add("spring.data.redis.port", () -> valkey.getMappedPort(6379));
        r.add("spring.data.redis.url", () -> "redis://" + valkey.getHost() + ":" + valkey.getMappedPort(6379));
    }

    @BeforeAll
    static void migrate() throws Exception {
        try (var conn =
                DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            var database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(conn));

            Liquibase liquibase =
                    new Liquibase("migrations/changelog.xml", new ClassLoaderResourceAccessor(), database);
            liquibase.update();
        }
    }

    @BeforeEach
    void cleanupDatabase() throws Exception {
        try (var conn = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement st = conn.createStatement()) {
            String truncate = "DO $$ DECLARE r RECORD; BEGIN "
                    + "FOR r IN (SELECT tablename FROM pg_tables WHERE schemaname = 'public' "
                    + "AND tablename NOT IN ('databasechangelog', 'databasechangeloglock')) LOOP "
                    + "EXECUTE 'TRUNCATE TABLE public.' || quote_ident(r.tablename) || ' RESTART IDENTITY CASCADE'; "
                    + "END LOOP; END $$;";

            st.execute(truncate);
        }
    }
}
