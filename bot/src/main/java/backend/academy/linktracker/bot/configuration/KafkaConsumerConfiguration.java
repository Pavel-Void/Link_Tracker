package backend.academy.linktracker.bot.configuration;

import backend.academy.linktracker.bot.properties.BotKafkaProperties;
import backend.academy.linktracker.bot.service.exception.LinkUpdateValidationException;
import io.confluent.kafka.serializers.KafkaAvroDeserializer;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "kafka", matchIfMissing = true)
public class KafkaConsumerConfiguration {

    @Bean
    public NewTopic linkUpdatesTopic(BotKafkaProperties properties) {
        return TopicBuilder.name(properties.getTopic())
                .partitions(properties.getPartitions())
                .replicas(properties.getReplicationFactor())
                .build();
    }

    @Bean
    public NewTopic linkUpdatesDlqTopic(BotKafkaProperties properties) {
        return TopicBuilder.name(properties.getDlqTopic())
                .partitions(properties.getPartitions())
                .replicas(properties.getReplicationFactor())
                .build();
    }

    @Bean
    public CommonErrorHandler kafkaErrorHandler(
            KafkaTemplate<Object, Object> kafkaTemplate, BotKafkaProperties properties) {
        var recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (consumerRecord, exception) ->
                        new TopicPartition(properties.getDlqTopic(), consumerRecord.partition()));

        long retries = Math.max(0, properties.getMaxAttempts() - 1L);
        var errorHandler =
                new DefaultErrorHandler(recoverer, new FixedBackOff(properties.getRetryBackoffMs(), retries));
        errorHandler.addNotRetryableExceptions(
                LinkUpdateValidationException.class,
                DeserializationException.class,
                SerializationException.class,
                IllegalArgumentException.class);
        return errorHandler;
    }

    @Bean
    @ConditionalOnProperty(
            prefix = "app.kafka",
            name = "serialization-format",
            havingValue = "json",
            matchIfMissing = true)
    public ConcurrentKafkaListenerContainerFactory<String, backend.academy.linktracker.bot.dto.LinkUpdate>
            linkUpdatesKafkaListenerContainerFactory(
                    ConsumerFactory<String, backend.academy.linktracker.bot.dto.LinkUpdate> consumerFactory,
                    CommonErrorHandler kafkaErrorHandler) {
        var factory =
                new ConcurrentKafkaListenerContainerFactory<String, backend.academy.linktracker.bot.dto.LinkUpdate>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public ConsumerFactory<String, Object> avroConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers, BotKafkaProperties properties) {
        Map<String, Object> config = new HashMap<>();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ConsumerConfig.GROUP_ID_CONFIG, properties.getGroupId());
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        config.put("spring.deserializer.key.delegate.class", StringDeserializer.class.getName());
        config.put("spring.deserializer.value.delegate.class", KafkaAvroDeserializer.class.getName());
        config.put("schema.registry.url", properties.getSchemaRegistryUrl());
        config.put("specific.avro.reader", false);
        return new DefaultKafkaConsumerFactory<>(config);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public ConcurrentKafkaListenerContainerFactory<String, Object> avroLinkUpdatesKafkaListenerContainerFactory(
            ConsumerFactory<String, Object> avroConsumerFactory, CommonErrorHandler kafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, Object>();
        factory.setConsumerFactory(avroConsumerFactory);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }
}
