package io.github.pavelvoid.linktracker.scrapper.web;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

public class IpRateLimitFilter extends OncePerRequestFilter {

    private final LoadingCache<String, RateLimiter> limits;
    private final byte[] serviceToken;
    private final boolean tokenConfigured;

    public IpRateLimitFilter(RateLimiterConfig config, String token) {
        tokenConfigured = token != null && !token.isBlank();
        serviceToken = tokenConfigured ? token.getBytes(StandardCharsets.UTF_8) : new byte[0];
        limits = Caffeine.newBuilder()
                .maximumSize(4096)
                .expireAfterAccess(Duration.ofMinutes(60))
                .build(ip -> RateLimiter.of(ip, config));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String token = request.getHeader("X-Service-Token");
        if (!tokenConfigured
                || token == null
                || !MessageDigest.isEqual(serviceToken, token.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }
        RateLimiter limiter = limits.get(request.getRemoteAddr());

        if (!limiter.acquirePermission()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }
        filterChain.doFilter(request, response);
    }
}
