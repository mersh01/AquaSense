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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GeographicAssetIntegrationTest extends PostgresIntegrationTest {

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
                .create("GIS Tenant", "TEN-GIS-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("gis-admin", "gis@example.com", "GIS Admin");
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
    void createsPointAssetAndQueriesByBoundingBox() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/gis/assets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "organizationUnitId":"%s",
                                  "assetType":"METER",
                                  "name":"Main line meter",
                                  "geometryType":"POINT",
                                  "latitude":9.032,
                                  "longitude":38.746,
                                  "locationSource":"GPS",
                                  "accuracyMeters":5.0
                                }
                                """,
                                orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID assetId = UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());

        MvcResult bbox = mockMvc.perform(get("/api/v1/gis/assets")
                        .param("minLat", "9.0")
                        .param("maxLat", "9.1")
                        .param("minLon", "38.7")
                        .param("maxLon", "38.8")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content =
                objectMapper.readTree(bbox.getResponse().getContentAsString()).get("content");
        assertThat(content).hasSize(1);
        assertThat(content.get(0).get("id").asText()).isEqualTo(assetId.toString());

        mockMvc.perform(get("/api/v1/gis/assets/{id}", assetId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());
    }

    @Test
    void createsServiceBoundaryPolygon() throws Exception {
        mockMvc.perform(post("/api/v1/gis/service-boundaries")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "organizationUnitId":"%s",
                                  "name":"North service area",
                                  "boundaryGeojson":{
                                    "type":"Polygon",
                                    "coordinates":[[[38.74,9.03],[38.75,9.03],[38.75,9.04],[38.74,9.04],[38.74,9.03]]]
                                  }
                                }
                                """,
                                orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult list = mockMvc.perform(get("/api/v1/gis/service-boundaries")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(list.getResponse().getContentAsString()).get("content"))
                .hasSize(1);
    }

    @Test
    void rejectsInvalidPointCoordinates() throws Exception {
        mockMvc.perform(post("/api/v1/gis/assets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "organizationUnitId":"%s",
                                  "assetType":"METER",
                                  "name":"Bad point",
                                  "geometryType":"POINT",
                                  "latitude":95.0,
                                  "longitude":38.0
                                }
                                """,
                                orgUnitId))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }
}