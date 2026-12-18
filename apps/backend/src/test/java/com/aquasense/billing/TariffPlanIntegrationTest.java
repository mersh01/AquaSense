package com.aquasense.billing;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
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
class TariffPlanIntegrationTest extends PostgresIntegrationTest {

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
                .create("Tariff Tenant", "TEN-TAR-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("tar-admin-01", "tar@example.com", "Tariff Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void createListAndGetTariffPlan() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "Residential flat",
                                  "code": "RES-FLAT-01",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 12.50,
                                  "fixedCharge": 2.00
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID planId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        mockMvc.perform(get("/api/v1/tariff-plans/{id}", planId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());

        var list = mockMvc.perform(get("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(list.getResponse().getContentAsString()).get("totalElements").asInt())
                .isEqualTo(1);
    }

    @Test
    void createSuccessorTariffVersionDeactivatesPriorPlan() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "Residential flat v1",
                                  "code": "RES-VERS-01",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 10.00,
                                  "fixedCharge": 1.00
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID planId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        MvcResult versioned = mockMvc.perform(post("/api/v1/tariff-plans/{id}/versions", planId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "effectiveFrom": "2026-07-01T00:00:00Z",
                                  "unitPrice": 12.00,
                                  "fixedCharge": 1.50,
                                  "name": "Residential flat v2"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID successorId = UUID.fromString(objectMapper
                .readTree(versioned.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());
        assertThat(successorId).isNotEqualTo(planId);

        var prior = objectMapper.readTree(mockMvc.perform(get("/api/v1/tariff-plans/{id}", planId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(prior.get("plan").get("status").asText()).isEqualTo("INACTIVE");
        assertThat(prior.get("plan").get("effectiveUntil").asText()).isEqualTo("2026-07-01T00:00:00Z");

        var list = objectMapper.readTree(mockMvc.perform(get("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(list.get("totalElements").asInt()).isEqualTo(2);
    }

    @Test
    void createSuccessorTieredTariffVersionDeactivatesPriorPlan() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "Tiered v1",
                                  "code": "TIER-VERS-01",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "fixedCharge": 2.00,
                                  "tiers": [
                                    {"minimumUsage": 0, "maximumUsage": 10, "unitPrice": 5.00},
                                    {"minimumUsage": 10, "unitPrice": 8.00}
                                  ]
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID planId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/tariff-plans/{id}/versions", planId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "effectiveFrom": "2027-01-01T00:00:00Z",
                                  "fixedCharge": 2.50,
                                  "name": "Tiered v2",
                                  "tiers": [
                                    {"minimumUsage": 0, "maximumUsage": 15, "unitPrice": 6.00},
                                    {"minimumUsage": 15, "unitPrice": 9.00}
                                  ]
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated());

        var list = objectMapper.readTree(mockMvc.perform(get("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(list.get("totalElements").asInt()).isEqualTo(2);
    }
}