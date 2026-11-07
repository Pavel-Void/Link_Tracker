package io.github.pavelvoid.linktracker.scrapper.configuration;

import io.github.pavelvoid.linktracker.scrapper.properties.HttpCircuitBreakerProperties;
import io.github.pavelvoid.linktracker.scrapper.properties.HttpRetryProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

@Configuration
public class ResilienceHttpConfiguration {

    @Bean
    public Retry httpRetry(HttpRetryProperties props) {
        Set<Integer> retryable = props.getRetryableStatuses();

        RetryConfig config = RetryConfig.custom()
                .maxAttempts(props.getMaxAttempts())
                .waitDuration(props.getBackoff())
                .retryOnException(ex -> {
                    if (ex instanceof RestClientResponseException rce) {
                        return retryable.contains(rce.getStatusCode().value());
                    }
                    return ex instanceof ResourceAccessException;
                })
                .build();

        return Retry.of("httpRetry", config);
    }

    @Bean
    public CircuitBreaker httpCircuitBreaker(HttpCircuitBreakerProperties props) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(props.getSlidingWindowSize())
                .minimumNumberOfCalls(props.getMinimumRequiredCalls())
                .failureRateThreshold(props.getFailureRateThreshold())
                .permittedNumberOfCallsInHalfOpenState(props.getPermittedCallsInHalfOpenState())
                .waitDurationInOpenState(props.getWaitDurationInOpenState())
                .build();

        return CircuitBreaker.of("httpCircuitBreaker", config);
    }
}
