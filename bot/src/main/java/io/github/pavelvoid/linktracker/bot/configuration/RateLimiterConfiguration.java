package io.github.pavelvoid.linktracker.bot.configuration;

import io.github.pavelvoid.linktracker.bot.properties.RateLimitProperties;
import io.github.pavelvoid.linktracker.bot.web.IpRateLimitFilter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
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
            RateLimiterConfig config,
            @org.springframework.beans.factory.annotation.Value("${app.service-token:}") String token) {
        FilterRegistrationBean<IpRateLimitFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new IpRateLimitFilter(config, token));
        bean.addUrlPatterns("/updates/*");
        bean.setOrder(1);
        return bean;
    }
}
