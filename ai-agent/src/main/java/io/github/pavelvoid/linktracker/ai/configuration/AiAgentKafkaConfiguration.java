package io.github.pavelvoid.linktracker.ai.configuration;

import io.github.pavelvoid.linktracker.ai.properties.AiAgentKafkaProperties;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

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
    public ConcurrentKafkaListenerContainerFactory<String, String> rawUpdatesKafkaListenerContainerFactory(
            ConsumerFactory<Object, Object> consumerFactory) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory(consumerFactory);
        return factory;
    }

    @Bean
    public KafkaTemplate<String, io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate>
            processedUpdatesKafkaTemplate(
                    ProducerFactory<String, io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate>
                            producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
