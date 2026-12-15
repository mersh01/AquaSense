package com.aquasense.customer;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Customer Tenant", "TEN-C-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate("customer-admin-7001", "cadmin@example.com", "Customer Admin");
        tenantMembershipService.grantMembership(tenantId, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void registersCustomerWithUniqueNumberPerTenant() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-1001",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Ada Water",
                                  "phone": "+251911000000",
                                  "email": "ada@example.com"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(body.get("customerNumber").asText()).isEqualTo("CUS-1001");

        mockMvc.perform(get("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", body.get("id").asText())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode accountsBody = objectMapper.readTree(accounts.getResponse().getContentAsString());
        assertThat(accountsBody.isArray()).isTrue();
        assertThat(accountsBody).hasSize(1);
        assertThat(accountsBody.get(0).get("accountNumber").asText()).isEqualTo("CUS-1001-A1");
    }

    @Test
    void searchesCustomersByNameFragment() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-SRCH",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Searchable Person"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/customers")
                        .param("q", "searchable")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsCrossTenantCustomerAccess() throws Exception {
        UUID otherTenant = tenantManagementService
                .create("Other Cus", "TEN-CO-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        mockMvc.perform(get("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant)))
                .andExpect(status().isForbidden());
    }
}