package io.github.pavelvoid.linktracker.scrapper.configuration;

import io.github.pavelvoid.linktracker.scrapper.properties.RateLimitProperties;
import io.github.pavelvoid.linktracker.scrapper.web.IpRateLimitFilter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RateLimiterConfiguration {

    @Bean
    public RateLimiterConfig rateLimiterConfig(RateLimitProperties props) {
        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitForPeriod(props.getLimitForPeriod())
                .limitRefreshPeriod(props.getRefreshPeriod())
                .timeoutDuration(Duration.ZERO)
                .build();
        return config;
    }

    @Bean
    public FilterRegistrationBean<IpRateLimitFilter> ipRateLimitFilter(
            RateLimiterConfig config, @Value("${app.service-token}") String token) {
        FilterRegistrationBean<IpRateLimitFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new IpRateLimitFilter(config, token));
        bean.addUrlPatterns("/links/*", "/tg-chat/*");
        bean.setOrder(1);
        return bean;
    }
}
