package com.aquasense.shared.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SensitiveEndpointRateLimitFilterTest {

    @Test
    void blocksPaymentCallbacksAboveConfiguredLimit() throws Exception {
        SensitiveEndpointRateLimitFilter filter =
                new SensitiveEndpointRateLimitFilter(properties(2, 600, 60));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        for (int attempt = 0; attempt < 2; attempt++) {
            filter.doFilter(callbackRequest("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"), response, chain);
        }
        filter.doFilter(callbackRequest("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void ignoresSpoofedTenantHeadersForTheSameClientAddress() throws Exception {
        SensitiveEndpointRateLimitFilter filter =
                new SensitiveEndpointRateLimitFilter(properties(2, 600, 60));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(callbackRequest("tenant-a"), response, chain);
        filter.doFilter(callbackRequest("tenant-b"), response, chain);
        filter.doFilter(callbackRequest("tenant-c"), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void onlyTrustsForwardedClientIpFromConfiguredProxies() {
        SensitiveEndpointRateLimitFilter filter = new SensitiveEndpointRateLimitFilter(
                new RateLimitProperties(true, 10, 10, 60, true, List.of("10.0.0.1"), 5_000));
        MockHttpServletRequest request = callbackRequest(null);
        request.setRemoteAddr("203.0.113.10");
        request.addHeader("X-Forwarded-For", "198.51.100.8, 10.0.0.1");
        assertThat(filter.resolveClientAddress(request)).isEqualTo("203.0.113.10");

        request.setRemoteAddr("10.0.0.1");
        assertThat(filter.resolveClientAddress(request)).isEqualTo("198.51.100.8");

        MockHttpServletRequest spoofed = callbackRequest(null);
        spoofed.setRemoteAddr("10.0.0.1");
        spoofed.addHeader("X-Forwarded-For", "203.0.113.99, 198.51.100.8, 10.0.0.1");
        assertThat(filter.resolveClientAddress(spoofed))
                .isEqualTo("198.51.100.8")
                .isNotEqualTo("203.0.113.99");
    }

    @Test
    void boundsCounterMapWhenAtCapacity() {
        SensitiveEndpointRateLimitFilter filter =
                new SensitiveEndpointRateLimitFilter(new RateLimitProperties(true, 1, 1, 1, false, List.of(), 2));
        assertThat(filter.tryConsume("PAYMENT_CALLBACK|203.0.113.10", 1)).isTrue();
        assertThat(filter.tryConsume("TELEMETRY_INGEST|203.0.113.11", 1)).isTrue();
        assertThat(filter.tryConsume("PAYMENT_CALLBACK|203.0.113.12", 1)).isFalse();
    }

    @Test
    void blocksPublicTranslationsAboveConfiguredLimit() throws Exception {
        SensitiveEndpointRateLimitFilter filter =
                new SensitiveEndpointRateLimitFilter(properties(120, 600, 1));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/translations");
        request.setRemoteAddr("203.0.113.20");

        filter.doFilter(request, response, chain);
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(1)).doFilter(any(), any());
    }

    private static RateLimitProperties properties(int payment, int telemetry, int translations) {
        return new RateLimitProperties(true, payment, telemetry, translations, false, List.of(), 5_000);
    }

    private static MockHttpServletRequest callbackRequest(String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments/callbacks/sandbox");
        request.setRemoteAddr("203.0.113.10");
        if (tenantId != null) {
            request.addHeader("X-Tenant-ID", tenantId);
        }
        return request;
    }
}
