package com.aquasense.gis;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "aquasense.security.dev-users.enabled=false")
class GisLocationAutoSyncPermissionIntegrationTest extends PostgresIntegrationTest {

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
    private AuthorizationService authorizationService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;
    private UUID deviceId;
    private final String adminPrincipal = "auto-sync-admin";
    private final String techPrincipal = "field-tech-map";

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Auto Sync Perm", "TEN-ASP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        authorizationService.bootstrapTenantRoles(tenantId);

        var admin = userIdentityService.findOrCreate(adminPrincipal, "autosync@example.com", "Auto Sync Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1,"allowedParentLevelIds":[]}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"South","code":"SOUTH","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-ASP",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Auto Sync Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-ASP",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID connectionId = UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());

        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-ASP-1",
                                  "externalDeviceId": "mqtt/asp-1"
                                }
                                """,
                                SEED_MODEL_ID))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId":"%s","serviceConnectionId":"%s","notes":"install"}
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult roleRes = mockMvc.perform(post("/api/v1/roles")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Field tech",
                                  "code": "FIELD_TECH",
                                  "description": "Update device location only",
                                  "permissionCodes": ["device.read", "device.update"]
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID roleId = UUID.fromString(
                objectMapper.readTree(roleRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(put("/api/v1/roles/{roleId}/permissions", roleId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"permissionCodes":["device.read","device.update"]}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        var tech = userIdentityService.findOrCreate(techPrincipal, "fieldtech@example.com", "Field Tech");
        tenantMembershipService.grantMembership(tenantId, tech.getId(), AuthorizationService.ROLE_TENANT_MEMBER);

        mockMvc.perform(post("/api/v1/user-roles")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"userId\":\"%s\",\"roleId\":\"%s\"}", tech.getId(), roleId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        assertThat(authorizationService.userHasPermission(tech.getId(), tenantId, "device.update")).isTrue();
        assertThat(authorizationService.userHasPermission(tech.getId(), tenantId, "gis.asset.manage")).isFalse();
    }

    @Test
    void locationSaveDoesNotAutoSyncWithoutGisAssetManage() throws Exception {
        mockMvc.perform(patch("/api/v1/devices/{id}/install-location", deviceId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, techPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude":9.01,
                                  "longitude":38.70,
                                  "locationSource":"FIELD_SURVEY"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult assets = mockMvc.perform(get("/api/v1/gis/assets")
                        .param("assetType", "METER")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content =
                objectMapper.readTree(assets.getResponse().getContentAsString()).get("content");
        assertThat(content).isEmpty();
    }
}