package com.aquasense.organization;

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
class OrganizationHierarchyIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Hierarchy Tenant", "TEN-H-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
    }

    @Test
    void descendantsReflectHierarchyAfterMove() throws Exception {
        UUID regionLevel = createLevel("Region", "REGION", 1, null);
        UUID zoneLevel =
                createLevel("Zone", "ZONE", 2, java.util.List.of(regionLevel));

        UUID regionA = createUnit(regionLevel, null, "Region A", "REG-A");
        UUID regionB = createUnit(regionLevel, null, "Region B", "REG-B");
        UUID zoneA1 = createUnit(zoneLevel, regionA, "Zone A1", "Z-A1");
        createUnit(zoneLevel, regionA, "Zone A2", "Z-A2");

        JsonNode descendantsBefore = readJson(getDescendants(regionA));
        assertThat(descendantsBefore).hasSize(2);

        mockMvc.perform(post("/api/v1/organization-units/{id}/move", zoneA1)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "newParentId": "%s"
                                }
                                """.formatted(regionB)))
                .andExpect(status().isOk());

        JsonNode regionADescendants = readJson(getDescendants(regionA));
        JsonNode regionBDescendants = readJson(getDescendants(regionB));
        assertThat(regionADescendants).hasSize(1);
        assertThat(regionBDescendants).hasSize(1);
        assertThat(regionBDescendants.get(0).asText()).isEqualTo(zoneA1.toString());
    }

    @Test
    void moveThatCreatesCycleIsRejected() throws Exception {
        UUID regionLevel = createLevel("Region", "REGION", 1, null);
        UUID zoneLevel =
                createLevel("Zone", "ZONE", 2, java.util.List.of(regionLevel));
        UUID wardLevel =
                createLevel("Ward", "WARD", 3, java.util.List.of(zoneLevel));

        UUID region = createUnit(regionLevel, null, "Region", "REG-1");
        UUID zone = createUnit(zoneLevel, region, "Zone", "ZONE-1");
        UUID ward = createUnit(wardLevel, zone, "Ward", "WARD-1");

        mockMvc.perform(post("/api/v1/organization-units/{id}/move", region)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "newParentId": "%s"
                                }
                                """.formatted(ward)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ancestorsIncludeParentChain() throws Exception {
        UUID regionLevel = createLevel("Region", "REGION", 1, null);
        UUID zoneLevel =
                createLevel("Zone", "ZONE", 2, java.util.List.of(regionLevel));

        UUID region = createUnit(regionLevel, null, "Region", "REG-X");
        UUID zone = createUnit(zoneLevel, region, "Zone", "ZONE-X");

        JsonNode ancestors = readJson(getAncestors(zone));
        assertThat(ancestors).hasSize(1);
        assertThat(ancestors.get(0).asText()).isEqualTo(region.toString());

        JsonNode children = readJson(getChildren(region));
        assertThat(children).hasSize(1);
        assertThat(children.get(0).asText()).isEqualTo(zone.toString());
    }

    private MvcResult getDescendants(UUID unitId) throws Exception {
        return mockMvc.perform(get("/api/v1/organization-units/{id}/descendants", unitId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private MvcResult getAncestors(UUID unitId) throws Exception {
        return mockMvc.perform(get("/api/v1/organization-units/{id}/ancestors", unitId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private MvcResult getChildren(UUID unitId) throws Exception {
        return mockMvc.perform(get("/api/v1/organization-units/{id}/children", unitId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private UUID createLevel(String name, String code, int depth, java.util.List<UUID> parentLevels)
            throws Exception {
        String parentsJson = "null";
        if (parentLevels != null && !parentLevels.isEmpty()) {
            parentsJson = "[\"%s\"]".formatted(parentLevels.getFirst());
        }
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": %d,
                                  "allowedParentLevelIds": %s
                                }
                                """.formatted(name, code, depth, parentsJson)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(readJson(result).get("id").asText());
    }

    private UUID createUnit(UUID levelId, UUID parentId, String name, String code) throws Exception {
        String parentJson = parentId == null ? "null" : "\"%s\"".formatted(parentId);
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "levelId": "%s",
                                  "parentId": %s,
                                  "name": "%s",
                                  "code": "%s",
                                  "description": "test"
                                }
                                """.formatted(levelId, parentJson, name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(readJson(result).get("id").asText());
    }
}