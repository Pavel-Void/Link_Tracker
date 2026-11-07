package io.github.pavelvoid.linktracker.scrapper.configuration;

import io.github.pavelvoid.linktracker.scrapper.properties.RateLimitProperties;
import io.github.pavelvoid.linktracker.scrapper.web.IpRateLimitFilter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import java.time.Duration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RateLimiterConfiguration {

    @Bean
    public RateLimiterRegistry rateLimiterRegistry(RateLimitProperties props) {
        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitForPeriod(props.getLimitForPeriod())
                .limitRefreshPeriod(props.getRefreshPeriod())
                .timeoutDuration(Duration.ZERO)
                .build();
        return RateLimiterRegistry.of(config);
    }

    @Bean
    public FilterRegistrationBean<IpRateLimitFilter> ipRateLimitFilter(RateLimiterRegistry registry) {
        FilterRegistrationBean<IpRateLimitFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new IpRateLimitFilter(registry));
        bean.addUrlPatterns("/links/*", "/tg-chat/*");
        bean.setOrder(1);
        return bean;
    }
}
