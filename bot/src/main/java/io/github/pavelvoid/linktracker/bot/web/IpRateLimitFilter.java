package io.github.pavelvoid.linktracker.bot.web;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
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

    private final Cache<String, RateLimiter> limiters = Caffeine.newBuilder()
            .maximumSize(4096)
            .expireAfterAccess(Duration.ofHours(1))
            .build();
    private final RateLimiterConfig config;
    private final byte[] token;

    public IpRateLimitFilter(RateLimiterConfig config, String token) {
        this.config = config;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String supplied = request.getHeader("X-Service-Token");
        if (token.length == 0
                || supplied == null
                || !MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }
        RateLimiter limiter = limiters.get(request.getRemoteAddr(), ip -> RateLimiter.of(ip, config));
        if (!limiter.acquirePermission()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }
        filterChain.doFilter(request, response);
    }
}
