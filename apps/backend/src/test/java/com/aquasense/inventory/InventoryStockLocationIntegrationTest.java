package com.aquasense.inventory;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryStockLocationIntegrationTest extends PostgresIntegrationTest {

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
    private UUID orgUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Stock Loc Tenant", "TEN-SL-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate("stock-loc-admin", "sl@example.com", "Stock Admin");
        tenantMembershipService.grantMembership(tenantId, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1, null);
        orgUnitId = createUnit(levelId, null, "Central warehouse", "WH-CENTRAL");
    }

    @Test
    void createsStockLocationForOrganizationUnit() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "Main store",
                                  "code": "STORE-01"
                                }
                                """.formatted(orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(body.get("organizationUnitId").asText()).isEqualTo(orgUnitId.toString());
        assertThat(body.get("code").asText()).isEqualTo("STORE-01");
    }

    private UUID createLevel(String name, String code, int depth, java.util.List<UUID> allowedParents)
            throws Exception {
        String allowedParentsJson = "null";
        if (allowedParents != null && !allowedParents.isEmpty()) {
            allowedParentsJson = "[\"%s\"]".formatted(allowedParents.getFirst());
        }
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": %d,
                                  "allowedParentLevelIds": %s
                                }
                                """
                                        .formatted(name, code, depth, allowedParentsJson))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createUnit(UUID levelId, UUID parentId, String name, String code) throws Exception {
        String parentJson = parentId == null ? "null" : "\"%s\"".formatted(parentId);
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "levelId": "%s",
                                  "parentId": %s,
                                  "name": "%s",
                                  "code": "%s"
                                }
                                """
                                        .formatted(levelId, parentJson, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}