package io.github.pavelvoid.linktracker.ai.configuration;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentKafkaProperties;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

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
    public NewTopic rawDlqTopic(AiAgentKafkaProperties properties) {
        return TopicBuilder.name(properties.getRawDlqTopic())
                .partitions(properties.getPartitions())
                .replicas(properties.getReplicationFactor())
                .build();
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, RawLinkUpdate> rawUpdatesKafkaListenerContainerFactory(
            ConsumerFactory<Object, Object> consumerFactory,
            KafkaTemplate<String, ProcessedLinkUpdate> template,
            AiAgentKafkaProperties properties) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, RawLinkUpdate>();
        var recoverer = new DeadLetterPublishingRecoverer(
                template, (record, error) -> new TopicPartition(properties.getRawDlqTopic(), record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2L));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        factory.setCommonErrorHandler(handler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        factory.setConsumerFactory(consumerFactory);
        return factory;
    }

    @Bean
    public KafkaTemplate<String, ProcessedLinkUpdate> processedUpdatesKafkaTemplate(
            ProducerFactory<String, ProcessedLinkUpdate> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
