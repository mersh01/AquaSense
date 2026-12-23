package com.aquasense.shared.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SensitiveEndpointRateLimitFilterTest {

    @Test
    void blocksPaymentCallbacksAboveConfiguredLimit() throws Exception {
        SensitiveEndpointRateLimitFilter filter =
                new SensitiveEndpointRateLimitFilter(new RateLimitProperties(true, 2, 600));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        for (int attempt = 0; attempt < 2; attempt++) {
            filter.doFilter(callbackRequest(), response, chain);
        }
        filter.doFilter(callbackRequest(), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        verify(chain, times(2)).doFilter(any(), any());
    }

    private static MockHttpServletRequest callbackRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments/callbacks/sandbox");
        request.setRemoteAddr("203.0.113.10");
        request.addHeader("X-Tenant-ID", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        return request;
    }
}