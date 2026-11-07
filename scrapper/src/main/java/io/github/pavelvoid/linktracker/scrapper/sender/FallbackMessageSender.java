package io.github.pavelvoid.linktracker.scrapper.sender;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

@Component
@Primary
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "http")
public class FallbackMessageSender implements MessageSender {

    private final HttpMessageSender httpSender;
    private final KafkaMessageSender kafkaSender;
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;

    @Override
    public void send(LinkUpdate update) {
        Runnable httpCall = Retry.decorateRunnable(
                httpRetry, CircuitBreaker.decorateRunnable(httpCircuitBreaker, () -> httpSender.send(update)));

        try {
            httpCall.run();
        } catch (Exception ex) {
            kafkaSender.send(update);
        }
    }
}
