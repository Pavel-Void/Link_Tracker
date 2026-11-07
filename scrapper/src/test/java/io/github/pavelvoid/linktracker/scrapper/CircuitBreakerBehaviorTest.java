package io.github.pavelvoid.linktracker.scrapper;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.reset;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientGithubClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.Duration;
import java.time.Instant;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClientResponseException;
import org.wiremock.spring.EnableWireMock;

@EnableWireMock
@TestPropertySource(
        properties = {
            "app.http.retry.max-attempts=1",
            "app.http.circuit-breaker.sliding-window-size=2",
            "app.http.circuit-breaker.minimum-required-calls=2",
            "app.http.circuit-breaker.failure-rate-threshold=50",
            "app.http.circuit-breaker.permitted-calls-in-half-open-state=2",
            "app.http.circuit-breaker.wait-duration-in-open-state=200ms",
            "spring.scheduling.enabled=false"
        })
class CircuitBreakerBehaviorTest extends IntegrationTestBase {

    @Autowired
    private ResilientGithubClient githubClient;

    @Autowired
    private CircuitBreaker httpCircuitBreaker;

    @BeforeEach
    void resetState() {
        reset();
        httpCircuitBreaker.reset();
    }

    @Test
    void opensAfterFailureThresholdAndShortCircuits() {
        stubForIssues(500);

        callIssuesIgnoringFailure();
        callIssuesIgnoringFailure();

        assertThat(httpCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThatThrownBy(this::callIssues).isInstanceOf(CallNotPermittedException.class);

        verify(2, getRequestedFor(urlPathEqualTo("/repos/owner/repo/issues")));
    }

    @Test
    void halfOpenSuccessfulCallsCloseCircuit() {
        stubForIssues(500);

        callIssuesIgnoringFailure();
        callIssuesIgnoringFailure();

        Awaitility.await()
                .pollDelay(Duration.ofMillis(220))
                .atMost(Duration.ofSeconds(1))
                .until(() -> true);

        reset();
        stubForIssues(200);

        callIssues();
        callIssues();

        assertThat(httpCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void halfOpenFailedCallsReopenCircuit() {
        stubForIssues(500);

        callIssuesIgnoringFailure();
        callIssuesIgnoringFailure();

        Awaitility.await()
                .pollDelay(Duration.ofMillis(220))
                .atMost(Duration.ofSeconds(1))
                .until(() -> true);

        reset();
        stubForIssues(500);

        callIssuesIgnoringFailure();
        callIssuesIgnoringFailure();

        assertThat(httpCircuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    private void stubForIssues(int status) {
        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .willReturn(aResponse()
                        .withStatus(status)
                        .withHeader("Content-Type", "application/json")
                        .withBody("[]")));
    }

    private void callIssues() {
        githubClient.getIssues("owner", "repo", "all", Instant.EPOCH.toString());
    }

    private void callIssuesIgnoringFailure() {
        try {
            callIssues();
        } catch (RestClientResponseException | CallNotPermittedException ex) {
            // ожидается сбой или обрыв цепи
        }
    }
}
