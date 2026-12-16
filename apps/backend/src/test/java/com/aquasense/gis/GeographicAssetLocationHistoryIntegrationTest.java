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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GeographicAssetLocationHistoryIntegrationTest extends PostgresIntegrationTest {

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
    private String adminPrincipal;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("GIS Hist Tenant", "TEN-GISH-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("gis-hist-admin", "gishist@example.com", "GIS Hist Admin");
        adminPrincipal = "gis-hist-admin";
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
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
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"Central","code":"CTR","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void recordsInitialAndUpdatedLocationsWithSourceAndAccuracy() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/gis/assets")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "organizationUnitId":"%s",
                                  "assetType":"METER",
                                  "name":"Meter A",
                                  "geometryType":"POINT",
                                  "latitude":9.032,
                                  "longitude":38.746,
                                  "locationSource":"GPS",
                                  "accuracyMeters":8.0
                                }
                                """,
                                orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID assetId = UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(patch("/api/v1/gis/assets/{id}/location", assetId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude":9.033,
                                  "longitude":38.747,
                                  "locationSource":"FIELD_SURVEY",
                                  "accuracyMeters":2.5,
                                  "changeKind":"CORRECTION",
                                  "notes":"Verified on site"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult history = mockMvc.perform(get("/api/v1/gis/assets/{id}/location-history", assetId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content =
                objectMapper.readTree(history.getResponse().getContentAsString()).get("content");
        assertThat(content).hasSize(2);
        assertThat(content.get(0).get("changeKind").asText()).isEqualTo("CORRECTION");
        assertThat(content.get(0).get("locationSource").asText()).isEqualTo("FIELD_SURVEY");
        assertThat(content.get(1).get("changeKind").asText()).isEqualTo("INITIAL");
        assertThat(content.get(1).get("locationSource").asText()).isEqualTo("GPS");
    }
}