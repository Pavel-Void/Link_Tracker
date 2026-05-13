package backend.academy.linktracker.scrapper.client;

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

    public List<GithubClient.GithubIssueResponse> getIssues(String owner, String repo, String state, String sinceIso) {
        Supplier<List<GithubClient.GithubIssueResponse>> supplier = Retry.decorateSupplier(
                httpRetry,
                CircuitBreaker.decorateSupplier(
                        httpCircuitBreaker, () -> delegate.getIssues(owner, repo, state, sinceIso)));
        return supplier.get();
    }

    public List<GithubClient.GithubPullResponse> getPulls(
            String owner, String repo, String state, String sort, String direction) {
        Supplier<List<GithubClient.GithubPullResponse>> supplier = Retry.decorateSupplier(
                httpRetry,
                CircuitBreaker.decorateSupplier(
                        httpCircuitBreaker, () -> delegate.getPulls(owner, repo, state, sort, direction)));
        return supplier.get();
    }
}
