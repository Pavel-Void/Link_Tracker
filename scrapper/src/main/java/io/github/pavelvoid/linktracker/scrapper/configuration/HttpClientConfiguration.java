package io.github.pavelvoid.linktracker.scrapper.configuration;

import static org.springframework.http.HttpHeaders.ACCEPT;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

import io.github.pavelvoid.linktracker.scrapper.client.BotClient;
import io.github.pavelvoid.linktracker.scrapper.client.GithubClient;
import io.github.pavelvoid.linktracker.scrapper.client.StackoverflowClient;
import io.github.pavelvoid.linktracker.scrapper.properties.BotClientProperties;
import io.github.pavelvoid.linktracker.scrapper.properties.GithubProperties;
import io.github.pavelvoid.linktracker.scrapper.properties.HttpClientTimeoutProperties;
import io.github.pavelvoid.linktracker.scrapper.properties.StackoverflowProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration
public class HttpClientConfiguration {

    @org.springframework.beans.factory.annotation.Value("${app.service-token}")
    private String serviceToken;

    private RestClient buildRestClient(String baseUrl, HttpClientTimeoutProperties timeouts) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) timeouts.getConnectTimeout().toMillis());
        requestFactory.setReadTimeout((int) timeouts.getReadTimeout().toMillis());

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    public GithubClient githubClient(GithubProperties properties, HttpClientTimeoutProperties timeouts) {
        RestClient restClient = buildRestClient(properties.getBaseUrl(), timeouts)
                .mutate()
                .defaultHeaders(headers -> {
                    if (properties.getToken() != null && !properties.getToken().isBlank()) {
                        headers.set(AUTHORIZATION, "Bearer " + properties.getToken());
                    }
                })
                .defaultHeader(ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(GithubClient.class);
    }

    @Bean
    public StackoverflowClient stackoverflowClient(
            StackoverflowProperties properties, HttpClientTimeoutProperties timeouts) {
        RestClient.Builder builder =
                buildRestClient(properties.getBaseUrl(), timeouts).mutate();
        String credential = properties.getAccessToken();
        if (credential == null || credential.isBlank()) credential = properties.getKey();
        if (credential != null && !credential.isBlank()) {
            builder.defaultHeader(AUTHORIZATION, "Bearer " + credential);
        }
        RestClient restClient = builder.build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(StackoverflowClient.class);
    }

    @Bean
    public BotClient botClient(BotClientProperties properties, HttpClientTimeoutProperties timeouts) {
        RestClient restClient = buildRestClient(properties.getBaseUrl(), timeouts)
                .mutate()
                .defaultHeader("X-Service-Token", serviceToken)
                .defaultHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(BotClient.class);
    }
}
