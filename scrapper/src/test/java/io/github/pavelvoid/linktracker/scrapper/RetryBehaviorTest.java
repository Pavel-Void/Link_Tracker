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
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientGithubClient;
import io.github.resilience4j.retry.Retry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClientResponseException;
import org.wiremock.spring.EnableWireMock;

@EnableWireMock
@TestPropertySource(
        properties = {
            "app.http.retry.max-attempts=3",
            "app.http.retry.backoff=200ms",
            "app.http.retry.retryable-statuses=500",
            "app.http.circuit-breaker.sliding-window-size=10",
            "app.http.circuit-breaker.minimum-required-calls=10",
            "app.http.circuit-breaker.failure-rate-threshold=100",
            "app.http.circuit-breaker.permitted-calls-in-half-open-state=5",
            "app.http.circuit-breaker.wait-duration-in-open-state=1s",
            "spring.scheduling.enabled=false"
        })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RetryBehaviorTest extends IntegrationTestBase {

    @Autowired
    private ResilientGithubClient githubClient;

    @Autowired
    private Retry httpRetry;

    @BeforeEach
    void resetWiremock() {
        reset();
    }

    @Test
    void retryOn5xxUntilSuccess() {
        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .inScenario("retry-5xx")
                .whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("second"));

        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .inScenario("retry-5xx")
                .whenScenarioStateIs("second")
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("third"));

        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .inScenario("retry-5xx")
                .whenScenarioStateIs("third")
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("[]")));

        List<?> issues = githubClient.getIssues("owner", "repo", "all", Instant.EPOCH.toString());
        assertThat(issues).isEmpty();

        verify(3, getRequestedFor(urlPathEqualTo("/repos/owner/repo/issues")));
    }

    @Test
    void noRetryOn4xx() {
        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .willReturn(aResponse().withStatus(400)));

        String since = Instant.EPOCH.toString();
        assertThatThrownBy(() -> githubClient.getIssues("owner", "repo", "all", since))
                .isInstanceOf(RestClientResponseException.class);

        verify(1, getRequestedFor(urlPathEqualTo("/repos/owner/repo/issues")));
    }

    @Test
    void constantBackoffIsRespected() {
        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .willReturn(aResponse().withStatus(500)));

        List<Instant> retryTimes = new CopyOnWriteArrayList<>();
        httpRetry.getEventPublisher().onRetry(event -> retryTimes.add(Instant.now()));

        String since = Instant.EPOCH.toString();
        assertThatThrownBy(() -> githubClient.getIssues("owner", "repo", "all", since))
                .isInstanceOf(RestClientResponseException.class);

        assertThat(retryTimes).hasSize(2);
        Duration diff = Duration.between(retryTimes.get(0), retryTimes.get(1));
        assertThat(diff).isGreaterThanOrEqualTo(Duration.ofMillis(150));
    }
}
