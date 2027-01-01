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
import java.util.Locale;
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
        RateLimitEndpointCategory category = resolveCategory(request);
        if (category == null) {
            filterChain.doFilter(request, response);
            return;
        }
        int limit = resolveLimit(category);
        if (!tryConsume(resolveKey(category, resolveClientAddress(request)), limit)) {
            response.sendError(429, "Rate limit exceeded");
            return;
        }
        filterChain.doFilter(request, response);
    }

    RateLimitEndpointCategory resolveCategory(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/v1/payments/callbacks/")) {
            return RateLimitEndpointCategory.PAYMENT_CALLBACK;
        }
        if (path.startsWith("/api/v1/telemetry/readings") && HttpMethod.POST.matches(request.getMethod())) {
            return RateLimitEndpointCategory.TELEMETRY_INGEST;
        }
        if ((path.startsWith("/api/v1/public/translations") || path.startsWith("/api/v1/public/languages"))
                && HttpMethod.GET.matches(request.getMethod())) {
            return RateLimitEndpointCategory.PUBLIC_TRANSLATION;
        }
        return null;
    }

    static String resolveKey(RateLimitEndpointCategory category, String clientAddress) {
        return category.name() + "|" + clientAddress;
    }

    String resolveClientAddress(HttpServletRequest request) {
        String remote = normalizeAddress(request.getRemoteAddr());
        if (!properties.trustForwardedHeaders()) {
            return remote;
        }
        if (properties.trustedProxyAddresses().stream().noneMatch(proxy -> proxy.equalsIgnoreCase(remote))) {
            return remote;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank()) {
            return remote;
        }
        String[] hops = forwarded.split(",");
        for (int index = hops.length - 1; index >= 0; index--) {
            String hop = normalizeAddress(hops[index]);
            if (hop.isEmpty() || "unknown".equals(hop)) {
                continue;
            }
            boolean trusted = properties.trustedProxyAddresses().stream()
                    .anyMatch(proxy -> proxy.equalsIgnoreCase(hop));
            if (!trusted) {
                return hop;
            }
        }
        return remote;
    }

    private static String normalizeAddress(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private int resolveLimit(RateLimitEndpointCategory category) {
        return switch (category) {
            case PAYMENT_CALLBACK -> properties.paymentCallbackMaxPerMinute();
            case TELEMETRY_INGEST -> properties.telemetryIngestMaxPerMinute();
            case PUBLIC_TRANSLATION -> properties.publicTranslationMaxPerMinute();
        };
    }

    boolean tryConsume(String key, int limit) {
        long windowStart = Instant.now().getEpochSecond() / 60;
        String windowKey = key + "|" + windowStart;
        if (counters.size() >= properties.maxCounterEntries() && !counters.containsKey(windowKey)) {
            pruneStaleWindows(windowStart);
        }
        if (counters.size() >= properties.maxCounterEntries() && !counters.containsKey(windowKey)) {
            return false;
        }
        WindowCounter counter = counters.computeIfAbsent(windowKey, ignored -> new WindowCounter());
        pruneStaleWindows(windowStart);
        return counter.count.incrementAndGet() <= limit;
    }

    private void pruneStaleWindows(long currentWindow) {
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
        if (counters.size() > properties.maxCounterEntries()) {
            counters.keySet().stream().limit(counters.size() - properties.maxCounterEntries()).forEach(counters::remove);
        }
    }

    private static final class WindowCounter {
        private final AtomicInteger count = new AtomicInteger();
    }
}