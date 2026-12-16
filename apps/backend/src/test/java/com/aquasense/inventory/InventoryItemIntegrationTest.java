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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryItemIntegrationTest extends PostgresIntegrationTest {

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
                .create("Inventory Tenant", "TEN-INV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate("inventory-admin-1", "inv@example.com", "Inventory Admin");
        tenantMembershipService.grantMembership(tenantId, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void createsItemWithUniqueCodePerTenant() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "MTR-15",
                                  "name": "15mm smart meter",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": true,
                                  "minimumStock": 10
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(body.get("itemCode").asText()).isEqualTo("MTR-15");
        assertThat(body.get("tracksSerial").asBoolean()).isTrue();

        UUID otherTenant = tenantManagementService
                .create("Other Inv", "TEN-OI-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        mockMvc.perform(get("/api/v1/inventory/items/" + body.get("id").asText())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant)))
                .andExpect(status().isForbidden());
    }
}