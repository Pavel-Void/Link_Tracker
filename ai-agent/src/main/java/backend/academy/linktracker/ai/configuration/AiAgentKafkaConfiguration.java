package backend.academy.linktracker.ai.configuration;

import backend.academy.linktracker.ai.properties.AiAgentKafkaProperties;
import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.dto.RawLinkUpdate;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

@Configuration
@EnableKafka
public class AiAgentKafkaConfiguration {

    @Bean
    public NewTopic rawUpdatesTopic(AiAgentKafkaProperties properties) {
        return TopicBuilder.name(properties.getRawTopic())
            .partitions(properties.getPartitions())
            .replicas(properties.getReplicationFactor())
            .build();
    }

    @Bean
    public NewTopic processedUpdatesTopic(AiAgentKafkaProperties properties) {
        return TopicBuilder.name(properties.getProcessedTopic())
            .partitions(properties.getPartitions())
            .replicas(properties.getReplicationFactor())
            .build();
    }

    @Bean
    public ConsumerFactory<String, RawLinkUpdate> rawUpdatesConsumerFactory(
        @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
        AiAgentKafkaProperties properties) {
        Map<String, Object> config = new HashMap<>();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ConsumerConfig.GROUP_ID_CONFIG, properties.getGroupId());
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        config.put(ErrorHandlingDeserializer.KEY_DESERIALIZER_CLASS, StringDeserializer.class);
        config.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JsonDeserializer.class);
        config.put(JsonDeserializer.TRUSTED_PACKAGES, "backend.academy.linktracker.ai.dto");
        config.put(JsonDeserializer.VALUE_DEFAULT_TYPE, RawLinkUpdate.class.getName());
        config.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaConsumerFactory<>(config);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, RawLinkUpdate> rawUpdatesKafkaListenerContainerFactory(
        ConsumerFactory<String, RawLinkUpdate> rawUpdatesConsumerFactory) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, RawLinkUpdate>();
        factory.setConsumerFactory(rawUpdatesConsumerFactory);
        return factory;
    }

    @Bean
    public ProducerFactory<String, ProcessedLinkUpdate> processedUpdatesProducerFactory(
        @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    public KafkaTemplate<String, ProcessedLinkUpdate> processedUpdatesKafkaTemplate(
        ProducerFactory<String, ProcessedLinkUpdate> processedUpdatesProducerFactory) {
        return new KafkaTemplate<>(processedUpdatesProducerFactory);
    }
}
