package com.aquasense.helpdesk;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.domain.RoleAccessScope;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TicketConversationIntegrationTest extends PostgresIntegrationTest {

    private static final String OWNER = "conversation-owner";
    private static final String OTHER = "conversation-other";
    private static final String ADMIN = "conversation-admin";
    private static final String AGENT = "conversation-agent";
    private static final String STAFF = "/api/v1/support/tickets/";
    private static final String SELF = "/api/v1/me/support/tickets/";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private TenantManagementService tenants;
    @Autowired private TenantMembershipService memberships;
    @Autowired private UserIdentityService users;
    @Autowired private AuthorizationService roles;
    @Autowired private TenantDatabaseSynchronization database;
    @Autowired private TransactionTemplate transactions;

    private UUID tenant;
    private UUID admin;
    private String customer;
    private String unit;
    private String level;
    private String ticket;
    private String self;
    private String staff;

    @BeforeEach
    void setUp() throws Exception {
        tenant = tenants.create("Conversation", "CHAT-" + UUID.randomUUID(), "UTC", "ETB").getId();
        admin = member(ADMIN, AuthorizationService.ROLE_TENANT_ADMIN);
        level = create("organization-levels", Map.of("name", "Area", "code", "AREA", "depth", 1));
        unit = unit("A");
        customer = link(OWNER);
        link(OTHER);
        ticket = ticket(unit);
        self = SELF + ticket + "/messages";
        staff = STAFF + ticket + "/messages";
    }

    @Test
    void photoAndMessageRequireAuthorizedTicketAndSameMessageAndAreIdempotent() throws Exception {
        String operation = UUID.randomUUID().toString();
        var first = reply(OWNER, self, operation, "Meter leak", PNG)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.hasPhoto").value(true))
                .andExpect(jsonPath("$.authorType").value("CUSTOMER"))
                .andExpect(jsonPath("$.authorId").doesNotExist()).andExpect(jsonPath("$.photoId").doesNotExist());
        String id = id(first);
        String photo = "/" + id + "/photo";
        reply(OWNER, self, operation, "Meter leak", PNG).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id));
        reply(OWNER, self, operation, "Different", PNG).andExpect(status().isConflict());
        reply(OWNER, self, operation, "Meter leak", new byte[12]).andExpect(status().isConflict());
        reply(OWNER, self, UUID.randomUUID().toString(), "Bad image", new byte[12]).andExpect(status().isBadRequest());
        reply(OWNER, self, UUID.randomUUID().toString(), " ", null).andExpect(status().isBadRequest());
        as(OWNER, get(self).param("size", "500")).andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalElements").value(1));
        as(OWNER, get(self + photo)).andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));
        as(ADMIN, get(staff + photo)).andExpect(status().isOk()).andExpect(content().bytes(PNG));
        as(OWNER, get(SELF + ticket(unit) + "/messages" + photo)).andExpect(status().isNotFound());
        as(OTHER, get(self)).andExpect(status().isForbidden());
        as(OTHER, get(self + photo)).andExpect(status().isForbidden());
        reply(OTHER, self, operation, "Not mine", PNG).andExpect(status().isForbidden());
        as(OWNER, get(staff)).andExpect(status().isForbidden());
        reply(OWNER, staff, operation, "Not staff", null).andExpect(status().isForbidden());
        as(OWNER, multipart("/api/v1/files").file("file", PNG)).andExpect(status().isForbidden());
        as(OWNER, get("/api/v1/files/" + UUID.randomUUID() + "/download")).andExpect(status().isForbidden());
        UUID secondTenant = tenants.create("Another utility", "CHAT-" + UUID.randomUUID(), "UTC", "ETB").getId();
        memberships.grantMembership(secondTenant, admin, AuthorizationService.ROLE_TENANT_ADMIN);
        mvc.perform(get(staff + photo).with(user(ADMIN)).header("X-Tenant-ID", secondTenant))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyPublicRepliesAreVisibleAndTerminalStatusesRejectNewOperations() throws Exception {
        String operation = UUID.randomUUID().toString();
        reply(ADMIN, staff, operation, "We are checking", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorType").value("STAFF"));
        as(OWNER, get(SELF + ticket)).andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.firstRespondedAt").isNotEmpty());
        change("IN_PROGRESS");
        reply(OWNER, self, UUID.randomUUID().toString(), "Thank you", null).andExpect(status().isCreated());
        for (String state : List.of("RESOLVED", "CLOSED")) {
            change(state);
            reply(OWNER, self, UUID.randomUUID().toString(), "Again", PNG).andExpect(status().isConflict());
            reply(ADMIN, staff, UUID.randomUUID().toString(), "Again", null).andExpect(status().isConflict());
            reply(ADMIN, staff, operation, "We are checking", null).andExpect(status().isCreated());
        }
        var result = as(OWNER, get(self).param("page", "1").param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].body").value("We are checking"))
                .andReturn().getResponse().getContentAsString();
        assertThat(result).doesNotContain("Staff only", "notes", "operationId");
    }

    @Test
    void organizationWideAccessDoesNotExpandScopedSupportPermissions() throws Exception {
        UUID agent = member(AGENT, AuthorizationService.ROLE_TENANT_MEMBER);
        String outside = STAFF + ticket(unit("B")) + "/messages";
        TenantContext.setTenantId(tenant);
        try {
            transactions.executeWithoutResult(tx -> {
                database.setLocalTenant(tenant);
                var org = roles.createCustomRole(tenant, "Org manager", "ORG_MANAGER", null);
                roles.replaceRolePermissions(tenant, org.getId(), List.of("organization.manage"), admin);
                roles.assignInitialRoleByCode(tenant, agent, org.getCode());
                var scoped = roles.createCustomRole(tenant, "Agent", "AGENT", null);
                roles.replaceRolePermissions(tenant, scoped.getId(),
                        List.of("support.ticket.read", "support.ticket.manage"), admin);
                roles.assignRole(tenant, agent, scoped.getId(), RoleAccessScope.ORGANIZATION_UNIT,
                        UUID.fromString(unit), null, null, null, null, admin);
            });
        } finally {
            TenantContext.clear();
        }
        as(AGENT, get(staff)).andExpect(status().isOk());
        reply(AGENT, staff, UUID.randomUUID().toString(), "Local reply", null).andExpect(status().isCreated());
        as(AGENT, get(outside)).andExpect(status().isForbidden());
        reply(AGENT, outside, UUID.randomUUID().toString(), "Outside", null).andExpect(status().isForbidden());
    }

    private UUID member(String principal, String role) {
        UUID id = users.findOrCreate(principal, principal + "@example.test", principal).getId();
        memberships.grantMembership(tenant, id, role);
        return id;
    }

    private String link(String principal) throws Exception {
        String id = create("customers", Map.of("customerNumber", principal, "customerType", "INDIVIDUAL",
                "fullName", principal));
        create("customers/" + id + "/user-links", Map.of("userId", member(principal, AuthorizationService.ROLE_CUSTOMER_PORTAL)));
        return id;
    }

    private String unit(String code) throws Exception {
        return create("organization-units", Map.of("name", "Unit " + code, "code", code, "levelId", level, "status", "ACTIVE"));
    }

    private String ticket(String org) throws Exception {
        return create("support/tickets", Map.of("customerId", customer, "organizationUnitId", org,
                "category", "SERVICE", "subject", "Leak", "description", "Pipe leak", "priority", "NORMAL"));
    }

    private void change(String state) throws Exception {
        as(ADMIN, patch(STAFF + ticket + "/status").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("status", state, "notes", "Staff only"))))
                .andExpect(status().isOk());
    }

    private ResultActions reply(String actor, String url, String operation, String text, byte[] photo) throws Exception {
        var form = multipart(url);
        if (photo != null) {
            form.file(new MockMultipartFile("photo", "site.png", "image/png", photo));
        }
        return as(actor, form.param("body", text).param("operationId", operation));
    }

    private String create(String path, Map<String, ?> body) throws Exception {
        return id(as(ADMIN, post("/api/v1/" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))).andExpect(status().isCreated()));
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("id").asText();
    }

    private ResultActions as(String principal, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(principal)).header("X-Tenant-ID", tenant).with(csrf()));
    }
}
