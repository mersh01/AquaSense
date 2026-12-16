package com.aquasense.authorization;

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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MembershipAndRoleRevocationIntegrationTest extends PostgresIntegrationTest {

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
    private UUID otherTenantId;
    private UUID targetUserId;
    private String targetPrincipal;
    private String adminPrincipal;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Revoke Tenant", "TEN-REV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Revoke Tenant", "TEN-REVB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("rev-admin", "revadmin@example.com", "Revoke Admin");
        adminPrincipal = "rev-admin";
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        var target = userIdentityService.findOrCreate("rev-target", "revtarget@example.com", "Target User");
        targetUserId = target.getId();
        targetPrincipal = "rev-target";
        tenantMembershipService.grantMembership(tenantId, targetUserId, AuthorizationService.ROLE_TENANT_MEMBER);
    }

    @Test
    void revokingRoleAssignmentAndMembershipImmediatelyRevokesAccess() throws Exception {
        // Create a custom role with customer.create
        MvcResult roleRes = mockMvc.perform(post("/api/v1/roles")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"name":"Customer Creator","code":"CUST_CREATOR","description":"Create customers","permissionCodes":["customer.create","customer.read"]}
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
                                {"permissionCodes":["customer.create","customer.read"]}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        // Assign role to target user
        MvcResult assignRes = mockMvc.perform(post("/api/v1/user-roles")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"userId\":\"%s\",\"roleId\":\"%s\"}", targetUserId, roleId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID assignmentId = UUID.fromString(
                objectMapper.readTree(assignRes.getResponse().getContentAsString()).get("id").asText());

        // List assignments includes it
        MvcResult listRes = mockMvc.perform(get("/api/v1/user-roles")
                        .param("userId", targetUserId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(listRes.getResponse().getContentAsString())).hasSize(2);

        // Target user has customer.create
        MvcResult permsBefore = mockMvc.perform(get("/api/v1/users/me/permissions")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, targetPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(permsBefore.getResponse().getContentAsString()).get("permissionCodes"))
                .anyMatch(n -> "customer.create".equals(n.asText()));

        // Cross-tenant revoke denied (404)
        mockMvc.perform(delete("/api/v1/user-roles/{id}", assignmentId)
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        // Revoke role assignment
        mockMvc.perform(delete("/api/v1/user-roles/{id}", assignmentId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isNoContent());

        // Target user immediately loses customer.create
        MvcResult permsAfter = mockMvc.perform(get("/api/v1/users/me/permissions")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, targetPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(permsAfter.getResponse().getContentAsString()).get("permissionCodes"))
                .noneMatch(n -> "customer.create".equals(n.asText()));

        // Revoke tenant membership as platform operator
        MvcResult revokeMem = mockMvc.perform(delete("/api/v1/platform/tenants/{tenantId}/memberships/{userId}", tenantId, targetUserId)
                        .with(SecurityMockMvcRequestPostProcessors.user("platform").roles("PLATFORM_OPERATOR"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode revokeJson = objectMapper.readTree(revokeMem.getResponse().getContentAsString());
        assertThat(revokeJson.get("status").asText()).isEqualTo("REVOKED");

        // Target user's /users/me/tenants no longer includes the revoked tenant
        MvcResult myTenants = mockMvc.perform(get("/api/v1/users/me/tenants")
                        .with(SecurityMockMvcRequestPostProcessors.user(targetPrincipal)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(myTenants.getResponse().getContentAsString())).isEmpty();
    }
}
