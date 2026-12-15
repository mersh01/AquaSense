package com.aquasense.organization;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.domain.RoleAccessScope;
import com.aquasense.authorization.infrastructure.RoleRepository;
import com.aquasense.authorization.infrastructure.UserRoleRepository;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrganizationScopeIntegrationTest extends PostgresIntegrationTest {

    private static final String SCOPED_USER = "scope-user-5001";
    private static final String ADMIN_USER = "scope-admin-5002";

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
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;
    private UUID regionAId;
    private UUID regionBId;
    private UUID zoneUnderAId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Scope Tenant", "TEN-SC-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate(ADMIN_USER, "admin@scope.test", "Scope Admin");
        var scoped = userIdentityService.findOrCreate(SCOPED_USER, "scoped@scope.test", "Scoped User");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, scoped.getId());

        UUID regionLevelId = createLevel("Region", "REG", 1, List.of());
        UUID zoneLevelId = createLevel("Zone", "ZONE", 2, List.of(regionLevelId));

        regionAId = createUnit(regionLevelId, null, "Region A", "REG-A");
        regionBId = createUnit(regionLevelId, null, "Region B", "REG-B");
        zoneUnderAId = createUnit(zoneLevelId, regionAId, "Zone A1", "ZONE-A1");

        var readerRole = authorizationService.createCustomRole(
                tenantId, "Scoped reader", "SCOPED_READER", "Subtree read only");
        authorizationService.replaceRolePermissions(
                tenantId,
                readerRole.getId(),
                List.of("organization.read"),
                admin.getId());

        removeTenantMemberRole(scoped.getId());
        authorizationService.assignRole(
                tenantId,
                scoped.getId(),
                readerRole.getId(),
                RoleAccessScope.SUBTREE,
                zoneUnderAId,
                null,
                null,
                null,
                null,
                admin.getId());
    }

    @Test
    @WithMockUser(username = SCOPED_USER)
    void subtreeAssignmentAllowsZoneAndDeniesSiblingRegion() throws Exception {
        mockMvc.perform(get("/api/v1/organization-units/" + zoneUnderAId).header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/organization-units/" + regionBId).header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isForbidden());
    }

    private void removeTenantMemberRole(UUID userId) {
        UUID memberRoleId = roleRepository
                .findByTenantIdAndCode(tenantId, AuthorizationService.ROLE_TENANT_MEMBER)
                .orElseThrow()
                .getId();
        userRoleRepository
                .findActiveByTenantIdAndUserId(tenantId, userId, Instant.now())
                .stream()
                .filter(assignment -> assignment.getRoleId().equals(memberRoleId))
                .forEach(userRoleRepository::delete);
    }

    private UUID createLevel(String name, String code, int depth, List<UUID> parentLevelIds) throws Exception {
        String parentsJson =
                objectMapper.writeValueAsString(parentLevelIds.stream().map(UUID::toString).toList());
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .header("X-Tenant-ID", tenantId.toString())
                        .with(user(ADMIN_USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"%s","code":"%s","depth":%d,"allowedParentLevelIds":%s}
                                """,
                                name, code, depth, parentsJson))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(readJson(result).get("id").asText());
    }

    private UUID createUnit(UUID levelId, UUID parentId, String name, String code) throws Exception {
        String parentJson = parentId == null ? "null" : "\"" + parentId + "\"";
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .header("X-Tenant-ID", tenantId.toString())
                        .with(user(ADMIN_USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"levelId":"%s","parentId":%s,"name":"%s","code":"%s","description":""}
                                """,
                                levelId, parentJson, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(readJson(result).get("id").asText());
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor user(String username) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user(username);
    }
}