package com.aquasense.payment;

import com.aquasense.payment.api.PaymentSandboxCallbackAuthFilter;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PaymentSandboxCallbackAuthFilterTest {

    @Test
    void rejectsSandboxCallbacksWhenDisabled() throws Exception {
        PaymentSandboxCallbackAuthFilter filter =
                new PaymentSandboxCallbackAuthFilter(mock(TenantSettingsQueryApi.class), false);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments/callbacks/sandbox");
        request.addHeader("X-Tenant-ID", "98a19e1d-0922-4965-aff6-fc2a41ff457f");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(404);
    }
}
