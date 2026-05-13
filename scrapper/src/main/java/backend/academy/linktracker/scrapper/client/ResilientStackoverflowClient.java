package backend.academy.linktracker.scrapper.client;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ResilientStackoverflowClient {

    private final StackoverflowClient delegate;
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;

    public StackoverflowClient.StackoverflowQuestionsResponse getQuestion(
            long id, String site, String key, String accessToken, String filter) {
        Supplier<StackoverflowClient.StackoverflowQuestionsResponse> supplier = Retry.decorateSupplier(
                httpRetry,
                CircuitBreaker.decorateSupplier(
                        httpCircuitBreaker, () -> delegate.getQuestion(id, site, key, accessToken, filter)));
        return supplier.get();
    }

    public StackoverflowClient.StackoverflowAnswersResponse getAnswers(
            long id, String site, String key, String accessToken, String filter) {
        Supplier<StackoverflowClient.StackoverflowAnswersResponse> supplier = Retry.decorateSupplier(
                httpRetry,
                CircuitBreaker.decorateSupplier(
                        httpCircuitBreaker, () -> delegate.getAnswers(id, site, key, accessToken, filter)));
        return supplier.get();
    }

    public StackoverflowClient.StackoverflowCommentsResponse getComments(
            long id, String site, String key, String accessToken, String filter) {
        Supplier<StackoverflowClient.StackoverflowCommentsResponse> supplier = Retry.decorateSupplier(
                httpRetry,
                CircuitBreaker.decorateSupplier(
                        httpCircuitBreaker, () -> delegate.getComments(id, site, key, accessToken, filter)));
        return supplier.get();
    }
}
