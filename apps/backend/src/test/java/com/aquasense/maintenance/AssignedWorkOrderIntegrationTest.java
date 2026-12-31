package com.aquasense.maintenance;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.maintenance.api.AssignedWorkApi;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssignedWorkOrderIntegrationTest extends PostgresIntegrationTest {

    private static final String MINE = "/api/v1/me/work-orders";
    private static final String WEB = "/api/v1/maintenance/work-orders";
    private static final String DISPATCH = "assigned-work-dispatch";
    private static final String TECH = "assigned-work-technician";
    private static final String OTHER = "assigned-work-peer";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TenantManagementService tenants;
    @Autowired UserIdentityService identities;
    @Autowired TenantMembershipService memberships;
    @Autowired AuthorizationService authorization;
    @Autowired TransactionTemplate transactions;
    @Autowired TenantDatabaseSynchronization database;
    @Autowired JdbcTemplate jdbc;
    @Autowired AssignedWorkApi fieldwork;

    private UUID tenant;
    private UUID technician;
    private UUID peer;
    private UUID unit;
    private UUID connection;

    @BeforeEach
    void setUp() throws Exception {
        tenant = createTenant();
        member(DISPATCH, AuthorizationService.ROLE_TENANT_ADMIN);
        technician = member(TECH, AuthorizationService.ROLE_TENANT_MEMBER);
        peer = member(OTHER, AuthorizationService.ROLE_TENANT_MEMBER);
        grantField(tenant, technician);
        UUID level = create("/api/v1/organization-levels", Map.of("name", "Area", "code", "AREA", "depth", 1));
        unit = create("/api/v1/organization-units", Map.of(
                "name", "West", "code", "WEST", "levelId", level, "status", "ACTIVE"));
        UUID customer = create("/api/v1/customers", Map.of(
                "customerNumber", "CU-01", "customerType", "INDIVIDUAL", "fullName", "Test customer"));
        String account = body(as(DISPATCH, get("/api/v1/customers/{id}/accounts", customer))
                .andExpect(status().isOk())).get(0).get("id").asText();
        connection = create("/api/v1/service-connections", Map.of("customerId", customer, "accountId", account,
                "organizationUnitId", unit, "connectionNumber", "SC-01", "serviceType", "POTABLE_WATER",
                "serviceAddress", "12 West St"));
    }

    @Test
    void requiresSeparatePermissionCurrentAssignmentAndActiveUnitEvenOnReplay() throws Exception {
        JsonNode order = dispatch("INSPECTION", technician);
        JsonNode peers = dispatch("FAULT", peer);
        String id = order.get("id").asText();
        ObjectNode accept = command(order, "ACCEPT");
        as(DISPATCH, get(MINE)).andExpect(status().isForbidden());
        as(OTHER, get(MINE + "/" + peers.get("id").asText())).andExpect(status().isForbidden());
        as(TECH, patch(WEB + "/{id}/assignment", peers.get("id").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("assignedTo", technician)))).andExpect(status().isForbidden());
        grantField(tenant, peer);
        as(OTHER, get(MINE + "/" + id)).andExpect(status().isNotFound());
        as(OTHER, get(WEB)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].assignedTo").value(peer.toString()));
        as(OTHER, get(WEB + "/" + id + "/evidence")).andExpect(status().isNotFound());
        as(OTHER, post(MINE + "/" + id + "/actions").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(accept))).andExpect(status().isNotFound());
        as(TECH, get(MINE).param("assignedTo", peer.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(jsonPath("$.content[0].number").value(order.get("number").asText()))
                .andExpect(jsonPath("$.content[0].issueType").value("INSPECTION"))
                .andExpect(jsonPath("$.content[0].address").value("12 West St"))
                .andExpect(jsonPath("$.summary.ASSIGNED").value(1));

        UUID secondTenant = createTenant();
        memberships.grantMembership(secondTenant, technician, AuthorizationService.ROLE_TENANT_MEMBER);
        grantField(secondTenant, technician);
        mvc.perform(get(MINE + "/" + id).with(user(TECH)).header("X-Tenant-ID", secondTenant))
                .andExpect(status().isNotFound());
        act(order, accept).andExpect(status().isOk());
        inTenant(tenant, () -> jdbc.update(
                "UPDATE organization_units SET status = 'INACTIVE' WHERE tenant_id = ? AND id = ?", tenant, unit));
        as(TECH, get(MINE)).andExpect(jsonPath("$.totalElements").value(0));
        act(order, accept).andExpect(status().isForbidden());
        memberships.revokeMembership(tenant, technician);
        as(TECH, get(MINE + "/" + id)).andExpect(status().isForbidden());
    }

    @Test
    void fieldRoleCannotReplaceReadOrExtendExpiredAccess() throws Exception {
        UUID fieldOnly = member("assigned-work-field-only", AuthorizationService.ROLE_CUSTOMER_PORTAL);
        grantField(tenant, fieldOnly);
        as("assigned-work-field-only", get(MINE)).andExpect(status().isForbidden());

        JsonNode order = dispatch("REPAIR", technician);
        ObjectNode accept = command(order, "ACCEPT");
        act(order, accept).andExpect(status().isOk());
        inTenant(tenant, () -> jdbc.update("""
                UPDATE user_roles SET valid_from = now() - interval '2 days', valid_until = now() - interval '1 day'
                WHERE tenant_id = ? AND user_id = ? AND role_id IN
                  (SELECT id FROM roles WHERE tenant_id = ? AND code = ?)
                """, tenant, technician, tenant, "FIELD_" + technician));
        act(order, accept).andExpect(status().isForbidden());
        as(TECH, get(MINE)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void replayReturnsOriginalReceiptWithoutRepeatingHistoryAndConcurrentNotes() throws Exception {
        JsonNode order = dispatch("LEAK", technician);
        act(order, command(order, "START")).andExpect(status().isConflict());
        ObjectNode accept = command(order, "ACCEPT");
        JsonNode accepted = body(act(order, accept).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED")).andExpect(jsonPath("$.acceptedAt").isNotEmpty()));
        JsonNode started = advance(accepted, "START");
        assertThat(started.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(body(act(order, accept).andExpect(status().isOk()))).isEqualTo(accepted);
        act(order, accept.deepCopy().put("notes", "changed")).andExpect(status().isConflict());
        act(order, command(accepted, "NOTE").put("notes", "stale")).andExpect(status().isConflict());

        ObjectNode note = command(started, "NOTE").put("notes", "Checked valve").put("latitude", 9.01)
                .put("longitude", 38.75).put("accuracyMeters", 6);
        var barrier = new CountDownLatch(2);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = java.util.stream.IntStream.range(0, 2).mapToObj(i -> executor.submit(() -> {
                barrier.countDown();
                assertThat(barrier.await(10, TimeUnit.SECONDS)).isTrue();
                return body(act(started, note).andExpect(status().isOk()));
            })).toList();
            JsonNode first = futures.get(0).get(30, TimeUnit.SECONDS);
            assertThat(futures.get(1).get(30, TimeUnit.SECONDS)).isEqualTo(first);
            assertThat(first.get("siteLatitude").asDouble()).isEqualTo(9.01);
            JsonNode complete = advance(first, "COMPLETE");
            assertThat(complete.get("status").asText()).isEqualTo("COMPLETED");
            act(complete, command(complete, "NOTE").put("notes", "too late")).andExpect(status().isConflict());
        }
        String id = order.get("id").asText();
        as(DISPATCH, get(WEB + "/" + id + "/evidence")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].recordedBy").value(technician.toString()));
        as(DISPATCH, get(WEB + "/" + id + "/status-history")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
        dispatch("FAULT", technician);
        as(TECH, get(MINE).param("status", "ASSIGNED").param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.summary.COMPLETED").value(1));
    }

    @Test
    void dispatchChangesInvalidateVersionsAndResetAcceptanceForNewAssignee() throws Exception {
        JsonNode order = dispatch("INSPECTION", technician);
        String path = WEB + "/" + order.get("id").asText() + "/assignment";
        ObjectNode accept = command(order, "ACCEPT");
        JsonNode accepted = body(act(order, accept).andExpect(status().isOk()));
        reassign(path, technician, "New dispatch instructions");
        act(order, command(accepted, "START")).andExpect(status().isConflict());
        reassign(path, peer, "Different technician");
        act(order, accept).andExpect(status().isNotFound());
        reassign(path, technician, "Reassigned back");
        act(order, command(accepted, "START")).andExpect(status().isConflict());
        as(TECH, get(MINE + "/" + order.get("id").asText())).andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedAt").isEmpty());
    }

    @Test
    void validatesFieldEvidenceAndRestrictsPhotosToTheUploader() throws Exception {
        JsonNode order = dispatch("LEAK", technician);
        ObjectNode note = command(order, "NOTE").put("notes", "Leak found");
        act(order, note.deepCopy().put("latitude", 12)).andExpect(status().isBadRequest());
        act(order, note.deepCopy().put("action", "ASSIGN")).andExpect(status().isBadRequest());
        note.putArray("photoUris").add("https://example.com/image.jpg");
        act(order, note).andExpect(status().isBadRequest());
        note.putArray("photoUris").add(uploadedBy(peer));
        act(order, note).andExpect(status().isNotFound());
        String owned = uploadedBy(technician);
        note.putArray("photoUris").add(owned);
        act(order, note).andExpect(status().isOk());
        act(order, note).andExpect(status().isOk());
        as(DISPATCH, get(WEB + "/" + order.get("id").asText() + "/evidence"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].photos[0].storageUri").value(owned));
    }

    @Test
    void meterCompletionRequiresSpecializedWorkflowWithFreshLockedAssignment() throws Exception {
        for (String type : List.of("METER_READING", "METER_INSTALLATION", "METER_REPLACEMENT")) {
            JsonNode order = dispatch(type, technician);
            JsonNode active = advance(advance(order, "ACCEPT"), "START");
            act(active, command(active, "COMPLETE")).andExpect(status().isConflict());
            UUID id = UUID.fromString(order.get("id").asText());
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(TECH, null, List.of()));
            try {
                assertThatThrownBy(() -> inTenant(tenant, () -> fieldwork.requireAssigned(id, Instant.EPOCH)))
                        .hasMessageContaining("changed");
                inTenant(tenant, () -> {
                    var task = fieldwork.requireAssigned(id, Instant.parse(active.get("updatedAt").asText()));
                    assertThat(task).isEqualTo(fieldwork.requireAssigned(id, null));
                    assertThat(task.issueType()).isEqualTo(type);
                    assertThat(task.serviceConnectionId()).isEqualTo(connection);
                    fieldwork.completeAssigned(id, "Specialized workflow completed");
                });
                assertThatThrownBy(() -> inTenant(tenant, () -> fieldwork.requireAssigned(id, null)))
                        .hasMessageContaining("in progress");
            } finally {
                SecurityContextHolder.clearContext();
            }
        }
    }

    private UUID createTenant() {
        return tenants.create("Assigned work", "WO-" + UUID.randomUUID(), "UTC", "ETB").getId();
    }

    private UUID member(String principal, String role) {
        UUID id = identities.findOrCreate(principal, principal + "@example.test", principal).getId();
        memberships.grantMembership(tenant, id, role);
        return id;
    }

    private void grantField(UUID tenantId, UUID userId) {
        inTenant(tenantId, () -> {
            // Explicit test-only provisioning: no built-in role owns or may delegate the new permission.
            String code = "FIELD_" + userId;
            UUID role = authorization.createCustomRole(tenantId, "Field technician", code, null).getId();
            authorization.assignInitialRoleByCode(tenantId, userId, code);
            jdbc.update("""
                    INSERT INTO role_permissions (role_id, permission_id)
                    SELECT ?, id FROM permissions WHERE code = 'maintenance.workorder.field'
                    """, role);
        });
    }

    private void inTenant(UUID tenantId, Runnable work) {
        TenantContext.setTenantId(tenantId);
        try {
            transactions.executeWithoutResult(tx -> {
                database.setLocalTenant(tenantId);
                work.run();
            });
        } finally {
            TenantContext.clear();
        }
    }

    private String uploadedBy(UUID userId) {
        UUID file = UUID.randomUUID();
        inTenant(tenant, () -> jdbc.update("""
                INSERT INTO stored_files (id, tenant_id, original_filename, content_type, size_bytes, content_sha256,
                                          storage_backend, storage_key, uploaded_by)
                VALUES (?, ?, 'photo.jpg', 'image/jpeg', 100, repeat('a', 64), 'LOCAL', ?, ?)
                """, file, tenant, tenant + "/" + file, userId));
        return "aquasense-file://" + file;
    }

    private UUID create(String path, Map<String, ?> values) throws Exception {
        return UUID.fromString(body(as(DISPATCH, post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(values))).andExpect(status().isCreated())).get("id").asText());
    }

    private JsonNode dispatch(String issue, UUID assignee) throws Exception {
        UUID request = create("/api/v1/maintenance/requests", Map.of("serviceConnectionId", connection,
                "issueType", issue, "description", "Inspect site", "priority", "HIGH"));
        UUID id = create(WEB, Map.of("maintenanceRequestId", request, "assignedTo", assignee));
        return body(as(DISPATCH, get(WEB + "/" + id)).andExpect(status().isOk()));
    }

    private void reassign(String path, UUID assignee, String notes) throws Exception {
        as(DISPATCH, patch(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("assignedTo", assignee, "notes", notes))))
                .andExpect(status().isOk());
    }

    private ObjectNode command(JsonNode order, String action) {
        return json.createObjectNode().put("operationId", UUID.randomUUID().toString())
                .put("expectedUpdatedAt", order.get("updatedAt").asText()).put("action", action);
    }

    private JsonNode advance(JsonNode order, String action) throws Exception {
        return body(act(order, command(order, action)).andExpect(status().isOk()));
    }

    private ResultActions act(JsonNode order, ObjectNode command) throws Exception {
        return as(TECH, post(MINE + "/" + order.get("id").asText() + "/actions")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(command)));
    }

    private ResultActions as(String principal, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("X-Tenant-ID", tenant).with(user(principal)).with(csrf()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }
}
