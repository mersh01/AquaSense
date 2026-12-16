package com.aquasense.platform.api;

import org.junit.jupiter.api.Test;
import com.aquasense.payment.api.PaymentSandboxCallbackAuthFilter;
import com.aquasense.platform.application.PlatformTenantLifecycleProperties;
import com.aquasense.shared.security.TenantAccessVerifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PlatformController.class)
@AutoConfigureMockMvc(addFilters = false)
class PlatformControllerWebMvcTest {

    @MockBean
    TenantAccessVerifier tenantAccessVerifier;

    @MockBean
  PaymentSandboxCallbackAuthFilter paymentSandboxCallbackAuthFilter;

    @MockBean
    PlatformTenantLifecycleProperties lifecycleProperties;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void platformInfoIsPublic() throws Exception {
        org.mockito.Mockito.when(lifecycleProperties.isRequiresApproval()).thenReturn(false);
        mockMvc.perform(get("/api/v1/platform/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("AquaSense"))
                .andExpect(jsonPath("$.apiBasePath").value("/api/v1"))
                .andExpect(jsonPath("$.tenantLifecycleRequiresApproval").value(false));
    }
}