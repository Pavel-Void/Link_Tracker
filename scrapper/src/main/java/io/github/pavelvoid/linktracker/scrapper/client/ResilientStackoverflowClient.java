package io.github.pavelvoid.linktracker.scrapper.client;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public class ResilientStackoverflowClient {

    private final StackoverflowClient delegate;
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;
    private final ScrapperMetrics metrics;

    public ResilientStackoverflowClient(
            StackoverflowClient delegate, Retry retry, CircuitBreaker breaker, ScrapperMetrics metrics) {
        this.delegate = delegate;
        this.httpRetry = retry;
        this.httpCircuitBreaker = CircuitBreaker.of("stackoverflow", breaker.getCircuitBreakerConfig());
        this.metrics = metrics;
    }

    public StackoverflowClient.StackoverflowQuestionsResponse getQuestion(long id, String site, String filter) {
        long start = System.currentTimeMillis();
        try {
            Supplier<StackoverflowClient.StackoverflowQuestionsResponse> supplier = Retry.decorateSupplier(
                    httpRetry,
                    CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> delegate.getQuestion(id, site, filter)));
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("external_source", "stackoverflow.com", System.currentTimeMillis() - start);
        }
    }

    public StackoverflowClient.StackoverflowAnswersResponse getAnswers(
            long id, String site, String filter, int page, long fromDate) {
        long start = System.currentTimeMillis();
        try {
            Supplier<StackoverflowClient.StackoverflowAnswersResponse> supplier = Retry.decorateSupplier(
                    httpRetry,
                    CircuitBreaker.decorateSupplier(
                            httpCircuitBreaker, () -> delegate.getAnswers(id, site, filter, page, fromDate)));
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("external_source", "stackoverflow.com", System.currentTimeMillis() - start);
        }
    }

    public StackoverflowClient.StackoverflowCommentsResponse getComments(
            long id, String site, String filter, int page, long fromDate) {
        long start = System.currentTimeMillis();
        try {
            Supplier<StackoverflowClient.StackoverflowCommentsResponse> supplier = Retry.decorateSupplier(
                    httpRetry,
                    CircuitBreaker.decorateSupplier(
                            httpCircuitBreaker, () -> delegate.getComments(id, site, filter, page, fromDate)));
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("external_source", "stackoverflow.com", System.currentTimeMillis() - start);
        }
    }
}
