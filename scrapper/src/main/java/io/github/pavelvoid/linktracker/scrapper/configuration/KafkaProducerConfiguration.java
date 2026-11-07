package io.github.pavelvoid.linktracker.scrapper.configuration;

import io.confluent.kafka.serializers.KafkaAvroSerializer;
import io.github.pavelvoid.linktracker.scrapper.properties.KafkaNotificationProperties;
import java.util.HashMap;
import java.util.Map;
import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

@Configuration
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "kafka", matchIfMissing = true)
public class KafkaProducerConfiguration {

    @Bean
    public NewTopic linkUpdatesTopic(KafkaNotificationProperties properties) {
        return TopicBuilder.name(properties.getTopic())
                .partitions(properties.getPartitions())
                .replicas(properties.getReplicationFactor())
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public ProducerFactory<String, GenericRecord> avroProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
            KafkaNotificationProperties properties) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, KafkaAvroSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.BATCH_SIZE_CONFIG, 32768);
        config.put(ProducerConfig.LINGER_MS_CONFIG, 20);
        config.put("schema.registry.url", properties.getSchemaRegistryUrl());
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public KafkaTemplate<String, GenericRecord> avroKafkaTemplate(
            ProducerFactory<String, GenericRecord> avroProducerFactory) {
        return new KafkaTemplate<>(avroProducerFactory);
    }
}
