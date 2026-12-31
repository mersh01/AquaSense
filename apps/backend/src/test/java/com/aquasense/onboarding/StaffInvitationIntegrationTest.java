package com.aquasense.onboarding;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.onboarding.support.TestSmsSender;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaffInvitationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private TenantManagementService tenants;

    @Autowired
    private UserIdentityService users;

    @Autowired
    private TenantMembershipService memberships;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OnboardingIdentityApi identity;

    private UUID tenantId;
    private UUID orgUnitId;
    private UUID memberRoleId;
    private UUID adminUserId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenants
                .create("Staff Invite Utility", "STF-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        adminUserId = users.findOrCreate("staff-admin", "staff-admin@example.com", "Staff Admin").getId();
        memberships.grantMembership(tenantId, adminUserId, AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1, null);
        orgUnitId = createUnit(levelId, null, "HQ", "HQ");

        memberRoleId = jdbc.queryForObject(
                "SELECT id FROM roles WHERE tenant_id = ? AND code = ?",
                UUID.class,
                tenantId,
                AuthorizationService.ROLE_TENANT_MEMBER);
    }

    @Test
    void inviteTenantMemberFailsWhenAdminLacksMemberMaterialPermissions() throws Exception {
        jdbc.update(
                """
                DELETE FROM role_permissions rp
                USING roles r, permissions p
                WHERE rp.role_id = r.id
                  AND rp.permission_id = p.id
                  AND r.tenant_id = ?
                  AND r.code = 'TENANT_ADMIN'
                  AND p.code IN ('inventory.material.request', 'inventory.material.return')
                """,
                tenantId);

        mockMvc.perform(post("/api/v1/staff-invitations")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "staff-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "inviteeName", "New Staff",
                                "phone", "+251911000078",
                                "organizationUnitId", orgUnitId,
                                "roleId", memberRoleId,
                                "accessScope", "SUBTREE"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void inviteAndAcceptHappyPath() throws Exception {
        String inviteResponse = mockMvc.perform(post("/api/v1/staff-invitations")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "staff-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "inviteeName", "New Staff",
                                "phone", "+251911000077",
                                "organizationUnitId", orgUnitId,
                                "roleId", memberRoleId,
                                "accessScope", "SUBTREE"))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode inviteJson = mapper.readTree(inviteResponse);
        String inviteUrl = inviteJson.get("inviteUrl").asText();
        String token = parseQueryParam(inviteUrl, "token");

        mockMvc.perform(post("/api/v1/public/onboarding/staff-invite/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("tenantId", tenantId, "token", token))))
                .andExpect(status().isOk());

        String startResponse = mockMvc.perform(post("/api/v1/public/onboarding/staff-invite/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "tenantId", tenantId, "token", token, "phone", "+251911000077"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        UUID challengeId = UUID.fromString(mapper.readTree(startResponse).get("challengeId").asText());
        String code = TestSmsSender.lastCode();

        String continuation = mockMvc.perform(post("/api/v1/public/onboarding/staff-invite/verify-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "tenantId", tenantId,
                                "challengeId", challengeId,
                                "phone", "+251911000077",
                                "code", code))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String continuationToken = mapper.readTree(continuation).get("continuation").asText();

        mockMvc.perform(post("/api/v1/public/onboarding/staff-invite/complete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "tenantId", tenantId,
                                "continuation", continuationToken,
                                "password", "Str0ngPass!"))))
                .andExpect(status().isNoContent());

        assertThat(identity.findUserIdByPhoneE164("+251911000077")).isPresent();
        assertThat(memberships.hasActiveMembership(
                        identity.findUserIdByPhoneE164("+251911000077").orElseThrow(), tenantId))
                .isTrue();
    }

    private UUID createLevel(String name, String code, int depth, java.util.List<UUID> allowedParents)
            throws Exception {
        String allowedParentsJson = "null";
        if (allowedParents != null && !allowedParents.isEmpty()) {
            allowedParentsJson = "[\"%s\"]".formatted(allowedParents.getFirst());
        }
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "staff-admin"))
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
        return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createUnit(UUID levelId, UUID parentId, String name, String code) throws Exception {
        String parentJson = parentId == null ? "null" : "\"%s\"".formatted(parentId);
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "staff-admin"))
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
        return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private static String parseQueryParam(String url, String key) throws Exception {
        URI uri = URI.create(url);
        String query = uri.getQuery();
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) {
                return kv[1];
            }
        }
        throw new IllegalArgumentException("Missing query param " + key);
    }
}