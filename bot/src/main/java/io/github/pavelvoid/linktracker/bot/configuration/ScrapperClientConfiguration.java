package io.github.pavelvoid.linktracker.bot.configuration;

import io.github.pavelvoid.linktracker.bot.properties.HttpClientTimeoutProperties;
import io.github.pavelvoid.linktracker.bot.properties.ScrapperProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ScrapperClientConfiguration {

    @Bean
    public RestClient scrapperRestClient(ScrapperProperties properties, HttpClientTimeoutProperties timeouts) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) timeouts.getConnectTimeout().toMillis());
        requestFactory.setReadTimeout((int) timeouts.getReadTimeout().toMillis());

        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
