package io.github.pavelvoid.linktracker.scrapper.client;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ResilientGithubClient {

    private final GithubClient delegate;
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;
    private final ScrapperMetrics metrics;

    @org.springframework.beans.factory.annotation.Value("${app.github.token:}")
    private String token;

    public boolean restrictedRepository(String owner, String repo) {
        if (token == null || token.isBlank()) return false;
        var metadata = Retry.decorateSupplier(
                        httpRetry,
                        CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> delegate.getRepository(owner, repo)))
                .get();
        return metadata == null || !"public".equals(metadata.visibility());
    }

    public List<GithubClient.GithubIssueResponse> getIssues(String owner, String repo, String state, String sinceIso) {
        return pages(page -> delegate.getIssues(owner, repo, state, sinceIso, page, 100), item -> false);
    }

    public List<GithubClient.GithubPullResponse> getPulls(
            String owner, String repo, String state, String sort, String direction, Instant since) {
        return pages(
                page -> delegate.getPulls(owner, repo, state, sort, direction, page, 100),
                pr -> pr.createdAt() != null && !pr.createdAt().isAfter(since));
    }

    private <T> List<T> pages(IntFunction<ResponseEntity<List<T>>> fetch, Predicate<T> stop) {
        long start = System.currentTimeMillis();
        List<T> result = new ArrayList<>();
        try {
            for (int page = 1; ; page++) {
                int current = page;
                ResponseEntity<List<T>> response = Retry.decorateSupplier(
                                httpRetry,
                                CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> fetch.apply(current)))
                        .get();
                List<T> body = java.util.Objects.requireNonNull(response.getBody(), "Empty GitHub response");
                result.addAll(body);
                String link = response.getHeaders().getFirst("Link");
                if (link == null
                        || !link.contains("rel=\"next\"")
                        || body.stream().anyMatch(stop)) {
                    return result;
                }
            }
        } finally {
            metrics.recordRequestDuration("external_source", "github.com", System.currentTimeMillis() - start);
        }
    }
}
