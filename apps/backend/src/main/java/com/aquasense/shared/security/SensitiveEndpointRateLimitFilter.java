package com.aquasense.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(0)
@EnableConfigurationProperties(RateLimitProperties.class)
public class SensitiveEndpointRateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public SensitiveEndpointRateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !properties.enabled();
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        Integer limit = resolveLimit(request);
        if (limit != null && !tryConsume(resolveKey(request), limit)) {
            response.sendError(429, "Rate limit exceeded");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private Integer resolveLimit(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/v1/payments/callbacks/")) {
            return properties.paymentCallbackMaxPerMinute();
        }
        if (path.startsWith("/api/v1/telemetry/readings") && HttpMethod.POST.matches(request.getMethod())) {
            return properties.telemetryIngestMaxPerMinute();
        }
        return null;
    }

    private static String resolveKey(HttpServletRequest request) {
        String path = request.getRequestURI();
        String client = request.getRemoteAddr();
        String tenant = request.getHeader("X-Tenant-ID");
        if (tenant != null && !tenant.isBlank()) {
            return path + "|" + tenant.trim() + "|" + client;
        }
        return path + "|" + client;
    }

    private boolean tryConsume(String key, int limit) {
        long windowStart = Instant.now().getEpochSecond() / 60;
        String windowKey = key + "|" + windowStart;
        WindowCounter counter = counters.computeIfAbsent(windowKey, ignored -> new WindowCounter());
        pruneStaleWindows(windowStart);
        return counter.count.incrementAndGet() <= limit;
    }

    private void pruneStaleWindows(long currentWindow) {
        if (counters.size() < 10_000) {
            return;
        }
        counters.keySet().removeIf(key -> {
            int separator = key.lastIndexOf('|');
            if (separator < 0) {
                return true;
            }
            try {
                long window = Long.parseLong(key.substring(separator + 1));
                return window < currentWindow - 2;
            } catch (NumberFormatException ex) {
                return true;
            }
        });
    }

    private static final class WindowCounter {
        private final AtomicInteger count = new AtomicInteger();
    }
}