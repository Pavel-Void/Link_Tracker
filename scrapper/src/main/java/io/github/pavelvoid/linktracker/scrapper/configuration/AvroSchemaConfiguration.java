package io.github.pavelvoid.linktracker.scrapper.configuration;

import java.io.IOException;
import java.io.InputStream;
import org.apache.avro.Schema;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

@Configuration
public class AvroSchemaConfiguration {

    private static final String AVRO_SCHEMA_PATH = "avro/link-update.avsc";

    @Bean(name = "linkUpdateAvroSchema")
    public Schema linkUpdateAvroSchema() {
        try (InputStream input = new ClassPathResource(AVRO_SCHEMA_PATH).getInputStream()) {
            return new Schema.Parser().parse(input);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось загрузить схему Avro: " + AVRO_SCHEMA_PATH, e);
        }
    }
}
