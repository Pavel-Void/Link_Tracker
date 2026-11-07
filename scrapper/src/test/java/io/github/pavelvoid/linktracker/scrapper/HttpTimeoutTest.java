package io.github.pavelvoid.linktracker.scrapper;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.pavelvoid.linktracker.scrapper.client.ResilientGithubClient;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClientException;
import org.wiremock.spring.EnableWireMock;

@EnableWireMock
@TestPropertySource(
        properties = {
            "app.http.connect-timeout=100ms",
            "app.http.read-timeout=200ms",
            "app.http.retry.max-attempts=1",
            "app.http.circuit-breaker.sliding-window-size=10",
            "app.http.circuit-breaker.minimum-required-calls=10",
            "app.http.circuit-breaker.failure-rate-threshold=100",
            "app.http.circuit-breaker.permitted-calls-in-half-open-state=5",
            "app.http.circuit-breaker.wait-duration-in-open-state=1s",
            "spring.scheduling.enabled=false"
        })
class HttpTimeoutTest extends IntegrationTestBase {

    @Autowired
    private ResilientGithubClient githubClient;

    @Test
    void whenResponseSlowerThanTimeout_requestFailsFast() {
        stubFor(get(urlPathEqualTo("/repos/owner/repo/issues"))
                .withQueryParam("state", equalTo("all"))
                .withQueryParam("since", matching(".*"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("[]")
                        .withFixedDelay(1000)));

        Instant startedAt = Instant.now();

        String since = Instant.EPOCH.toString();
        assertThatThrownBy(() -> githubClient.getIssues("owner", "repo", "all", since))
                .isInstanceOf(RestClientException.class);

        Duration elapsed = Duration.between(startedAt, Instant.now());
        assertThat(elapsed).isLessThan(Duration.ofMillis(1000));
    }
}
