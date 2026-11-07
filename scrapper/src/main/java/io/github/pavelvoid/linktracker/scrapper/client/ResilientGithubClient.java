package io.github.pavelvoid.linktracker.scrapper.client;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.List;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ResilientGithubClient {

    private final GithubClient delegate;
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;
    private final ScrapperMetrics metrics;

    public List<GithubClient.GithubIssueResponse> getIssues(String owner, String repo, String state, String sinceIso) {
        long start = System.currentTimeMillis();
        try {
            Supplier<List<GithubClient.GithubIssueResponse>> supplier = Retry.decorateSupplier(
                    httpRetry,
                    CircuitBreaker.decorateSupplier(
                            httpCircuitBreaker, () -> delegate.getIssues(owner, repo, state, sinceIso)));
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("external_source", "github.com", System.currentTimeMillis() - start);
        }
    }

    public List<GithubClient.GithubPullResponse> getPulls(
            String owner, String repo, String state, String sort, String direction) {
        long start = System.currentTimeMillis();
        try {
            Supplier<List<GithubClient.GithubPullResponse>> supplier = Retry.decorateSupplier(
                    httpRetry,
                    CircuitBreaker.decorateSupplier(
                            httpCircuitBreaker, () -> delegate.getPulls(owner, repo, state, sort, direction)));
            return supplier.get();
        } finally {
            metrics.recordRequestDuration("external_source", "github.com", System.currentTimeMillis() - start);
        }
    }
}
