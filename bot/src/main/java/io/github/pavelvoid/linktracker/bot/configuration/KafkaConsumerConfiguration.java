package io.github.pavelvoid.linktracker.bot.configuration;

import io.confluent.kafka.serializers.KafkaAvroDeserializer;
import io.github.pavelvoid.linktracker.bot.properties.BotKafkaProperties;
import io.github.pavelvoid.linktracker.bot.service.exception.LinkUpdateValidationException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableKafka
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaConsumerConfiguration {

    @Bean
    public NewTopic linkUpdatesTopic(BotKafkaProperties properties) {
        if ("avro".equals(properties.getSerializationFormat())
                && ("link.processed-updates".equals(properties.getTopic())
                        || "link.raw-updates".equals(properties.getTopic()))) {
            throw new IllegalStateException("Use APP_KAFKA_TOPIC=link-updates for direct Avro delivery");
        }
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
    @ConditionalOnProperty(
            prefix = "app.kafka",
            name = "serialization-format",
            havingValue = "json",
            matchIfMissing = true)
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
    public ConcurrentKafkaListenerContainerFactory<String, io.github.pavelvoid.linktracker.bot.dto.LinkUpdate>
            linkUpdatesKafkaListenerContainerFactory(
                    ConsumerFactory<String, io.github.pavelvoid.linktracker.bot.dto.LinkUpdate> consumerFactory,
                    CommonErrorHandler kafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<
                String, io.github.pavelvoid.linktracker.bot.dto.LinkUpdate>();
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
    public ProducerFactory<String, byte[]> dlqProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public KafkaTemplate<String, byte[]> dlqKafkaTemplate(ProducerFactory<String, byte[]> dlqProducerFactory) {
        return new KafkaTemplate<>(dlqProducerFactory);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public CommonErrorHandler avroKafkaErrorHandler(
            KafkaTemplate<String, byte[]> dlqKafkaTemplate, BotKafkaProperties properties) {
        ConsumerRecordRecoverer recoverer = (record, exception) -> {
            String key = record.key() == null ? null : record.key().toString();
            byte[] value = resolveDlqValue(record, exception);
            try {
                assert key != null;
                dlqKafkaTemplate
                        .send(properties.getDlqTopic(), record.partition(), key, value)
                        .get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException("Не удалось опубликовать сообщение в DLQ", e);
            }
        };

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

    private static byte[] resolveDlqValue(
            org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record, Exception exception) {
        if (exception instanceof DeserializationException deserializationException) {
            byte[] data = deserializationException.getData();
            if (data != null) {
                return data;
            }
        }
        Object value = record.value();
        if (value instanceof byte[] bytes) {
            return bytes;
        }
        return String.valueOf(value).getBytes(StandardCharsets.UTF_8);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "avro")
    public ConcurrentKafkaListenerContainerFactory<String, Object> avroLinkUpdatesKafkaListenerContainerFactory(
            ConsumerFactory<String, Object> avroConsumerFactory, CommonErrorHandler avroKafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, Object>();
        factory.setConsumerFactory(avroConsumerFactory);
        factory.setCommonErrorHandler(avroKafkaErrorHandler);
        return factory;
    }
}
