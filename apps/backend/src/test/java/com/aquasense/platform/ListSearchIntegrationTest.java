package com.aquasense.platform;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class ListSearchIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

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

    @Test
    void listEndpointsFilterByOptionalQueryWithoutChangingUnfilteredResults() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID tenantId = tenantManagementService
                .create("Search Tenant", "TEN-SRCH-" + suffix, "UTC", "ETB")
                .getId();
        String principal = "search-admin-" + suffix;
        var admin = userIdentityService.findOrCreate(principal, principal + "@example.com", "Search Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createdId(postJson(tenantId, principal, "/api/v1/organization-levels", """
                {"name":"Zone","code":"ZONE","depth":1,"allowedParentLevelIds":[]}
                """));
        UUID unitId = createdId(postJson(tenantId, principal, "/api/v1/organization-units", """
                {"name":"North","code":"NORTH","levelId":"%s","status":"ACTIVE"}
                """.formatted(levelId)));
        UUID customerId = createdId(postJson(tenantId, principal, "/api/v1/customers", """
                {"customerNumber":"CUS-SRCH","customerType":"INDIVIDUAL","fullName":"Search Customer"}
                """));
        UUID accountId = UUID.fromString(objectMapper.readTree(getJson(tenantId, principal,
                "/api/v1/customers/" + customerId + "/accounts").getResponse().getContentAsString()).get(0).get("id").asText());

        createdId(postJson(tenantId, principal, "/api/v1/service-connections", """
                {"customerId":"%s","accountId":"%s","organizationUnitId":"%s","connectionNumber":"SC-FIND","serviceType":"POTABLE_WATER","serviceAddress":"Find Street"}
                """.formatted(customerId, accountId, unitId)));
        createdId(postJson(tenantId, principal, "/api/v1/service-connections", """
                {"customerId":"%s","accountId":"%s","organizationUnitId":"%s","connectionNumber":"SC-OTHER","serviceType":"POTABLE_WATER","serviceAddress":"Other Street"}
                """.formatted(customerId, accountId, unitId)));

        JsonNode allConnections = content(getJson(tenantId, principal, "/api/v1/service-connections?size=50"));
        JsonNode foundConnections = content(getJson(tenantId, principal, "/api/v1/service-connections?size=50&q=FIND"));
        assertThat(allConnections).hasSize(2);
        assertThat(foundConnections).hasSize(1);
        assertThat(foundConnections.get(0).get("connectionNumber").asText()).isEqualTo("SC-FIND");

        postJson(tenantId, principal, "/api/v1/devices", """
                {"deviceModelId":"%s","serialNumber":"SN-FIND","externalDeviceId":"mqtt/find-%s"}
                """.formatted(SEED_MODEL_ID, suffix));
        postJson(tenantId, principal, "/api/v1/devices", """
                {"deviceModelId":"%s","serialNumber":"SN-OTHER","externalDeviceId":"mqtt/other-%s"}
                """.formatted(SEED_MODEL_ID, suffix));
        JsonNode foundDevices = content(getJson(tenantId, principal, "/api/v1/devices?size=50&q=SN-FIND"));
        assertThat(foundDevices).hasSize(1);
        assertThat(foundDevices.get(0).get("serialNumber").asText()).isEqualTo("SN-FIND");

        postJson(tenantId, principal, "/api/v1/gis/service-boundaries", """
                {"organizationUnitId":"%s","name":"Find area","boundaryGeojson":{"type":"Polygon","coordinates":[[[38.74,9.03],[38.75,9.03],[38.75,9.04],[38.74,9.04],[38.74,9.03]]]}}
                """.formatted(unitId));
        postJson(tenantId, principal, "/api/v1/gis/service-boundaries", """
                {"organizationUnitId":"%s","name":"Other area","boundaryGeojson":{"type":"Polygon","coordinates":[[[38.76,9.03],[38.77,9.03],[38.77,9.04],[38.76,9.04],[38.76,9.03]]]}}
                """.formatted(unitId));
        JsonNode foundBoundaries = content(getJson(tenantId, principal, "/api/v1/gis/service-boundaries?size=50&q=Find"));
        assertThat(foundBoundaries).hasSize(1);
        assertThat(foundBoundaries.get(0).get("name").asText()).isEqualTo("Find area");
        assertThat(foundBoundaries.get(0).get("organizationUnitName").asText()).isEqualTo("North");

        UUID connectionId = UUID.fromString(foundConnections.get(0).get("id").asText());
        UUID requestId = createdId(postJson(tenantId, principal, "/api/v1/maintenance/requests", """
                {"serviceConnectionId":"%s","issueType":"LEAK","description":"Search leak","priority":"NORMAL"}
                """.formatted(connectionId)));
        JsonNode workOrder = objectMapper.readTree(postJson(tenantId, principal, "/api/v1/maintenance/work-orders", """
                {"maintenanceRequestId":"%s"}
                """.formatted(requestId)).getResponse().getContentAsString());
        String number = workOrder.get("number").asText();
        JsonNode foundOrders = content(getJson(tenantId, principal, "/api/v1/maintenance/work-orders?size=50&q=" + number));
        assertThat(foundOrders).hasSize(1);
        assertThat(foundOrders.get(0).get("number").asText()).isEqualTo(number);
        assertThat(content(getJson(tenantId, principal, "/api/v1/maintenance/work-orders?size=50"))).isNotEmpty();
    }

    private JsonNode content(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
    }

    private MvcResult getJson(UUID tenantId, String principal, String path) throws Exception {
        return mockMvc.perform(get(path)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, principal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private MvcResult postJson(UUID tenantId, String principal, String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, principal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private UUID createdId(MvcResult result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}
