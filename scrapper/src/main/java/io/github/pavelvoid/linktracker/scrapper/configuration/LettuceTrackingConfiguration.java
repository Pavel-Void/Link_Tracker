package io.github.pavelvoid.linktracker.scrapper.configuration;

import io.lettuce.core.RedisClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

@Slf4j
@Configuration
@ConditionalOnProperty(name = "app.cache.client-tracking.enabled", havingValue = "true", matchIfMissing = true)
public class LettuceTrackingConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.cache.client-tracking.enabled", havingValue = "true")
    public RedisClient redisClient() {
        log.info("Создание RedisClient для поддержки отслеживания клиентов");
        return RedisClient.create();
    }

    @Bean
    @ConditionalOnProperty(name = "app.cache.client-tracking.enabled", havingValue = "true")
    public ClientTrackingInitializer clientTrackingInitializer(LettuceConnectionFactory connectionFactory) {
        return new ClientTrackingInitializer(connectionFactory);
    }

    @Slf4j
    public static class ClientTrackingInitializer {

        public ClientTrackingInitializer(LettuceConnectionFactory connectionFactory) {
            try {
                var connection = connectionFactory.getConnection();
                log.info("Отслеживание клиентов инициализируется через LettuceConnectionFactory");
                connection.close();
            } catch (Exception e) {
                log.warn("Не удалось инициализировать отслеживание клиентов.", e);
            }
        }
    }
}
