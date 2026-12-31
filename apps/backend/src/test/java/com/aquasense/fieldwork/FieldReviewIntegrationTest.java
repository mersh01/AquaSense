package com.aquasense.fieldwork;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.aquasense.inventory.application.CustodyStockLocationService;
import com.aquasense.inventory.application.InventorySerialUnitService;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FieldReviewIntegrationTest extends PostgresIntegrationTest {
    static final String MANAGER = "mobile-dispatch", TECH = "mobile-installer", OWNER = "mobile-water-customer";
    static final String PORTAL = "/api/v1/me/portal/";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TenantManagementService tenants;
    @Autowired UserIdentityService users;
    @Autowired TenantMembershipService memberships;
    @Autowired AuthorizationService roles;
    @Autowired TenantDatabaseSynchronization database;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired CustodyStockLocationService custodyStockLocationService;
    @Autowired InventorySerialUnitService inventorySerialUnitService;
    UUID tenant;

    @Test
    void assignedInstallationRequiresEvidenceOwnershipConsentAndIndependentProcessing() throws Exception {
        tenant = tenants.create("Review test", "REV-" + UUID.randomUUID(), "UTC", "ETB").getId();
        var manager = member(MANAGER, AuthorizationService.ROLE_TENANT_ADMIN);
        var tech = member(TECH, AuthorizationService.ROLE_TENANT_MEMBER);
        var owner = member(OWNER, AuthorizationService.ROLE_CUSTOMER_PORTAL);
        var other = member("other-customer", AuthorizationService.ROLE_CUSTOMER_PORTAL);
        grant(manager, "telemetry.manual.submit");
        grant(tech, "maintenance.workorder.field", "file.upload", "inventory.serial.read", "inventory.material.use",
                "device.install", "device.update", "device.read");
        String level = create("organization-levels", Map.of("name", "Area", "code", "AREA", "depth", 1));
        String org = create("organization-units", Map.of("name", "North", "code", "N", "levelId", level, "status", "ACTIVE"));
        String customer = link(owner, "A");
        link(other, "B");
        String account = result(as(MANAGER, get("/api/v1/customers/" + customer + "/accounts")), 200)
                .get(0).path("id").asText();
        String connection = create("service-connections", Map.of("customerId", customer, "accountId", account,
                "organizationUnitId", org, "connectionNumber", "W-1", "serviceType", "POTABLE_WATER",
                "serviceAddress", "25 River Road"));
        String request = result(send(OWNER, PORTAL + "service-requests", Map.of(
                "serviceConnectionId", connection, "issueType", "METER_INSTALLATION",
                "description", "Install at 25 River Road", "priority", "NORMAL")), 201).path("id").asText();
        String order = create("maintenance/work-orders", Map.of("maintenanceRequestId", request, "assignedTo", tech));
        String path = "/api/v1/me/work-orders/" + order;
        String field = "/api/v1/me/field-work/" + order;
        JsonNode current = result(as(TECH, get(path)), 200);
        for (String action : new String[]{"ACCEPT", "START"}) {
            current = result(send(TECH, path + "/actions", Map.of("operationId", UUID.randomUUID(),
                    "expectedUpdatedAt", current.path("updatedAt").asText(), "action", action)), 200);
        }
        String location = create("inventory/locations", Map.of("organizationUnitId", org, "name", "Store", "code", "S"));
        String item = create("inventory/items", Map.of("itemCode", "MTR", "name", "Meter", "category", "METER",
                "unitOfMeasure", "EACH", "tracksSerial", true));
        String unit = create("inventory/serials", Map.of("inventoryItemId", item, "stockLocationId", location,
                "serialNumber", "A100", "referenceNumber", "G-1"));
        String device = create("devices", Map.of("deviceModelId", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                "serialNumber", "A100", "externalDeviceId", "mobile-" + UUID.randomUUID()));
        send(MANAGER, "/api/v1/inventory/serials/" + unit + "/link-device?issue=false",
                Map.of("deviceId", device)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_STOCK"));
        moveMeterToTechnicianCustody(tech, org, UUID.fromString(unit));
        as(TECH, get(field + "/meters")).andExpect(status().isOk()).andExpect(jsonPath("$[0].unitId").value(unit));
        var body = json.createObjectNode().put("operationId", UUID.randomUUID().toString())
                .put("expectedUpdatedAt", current.path("updatedAt").asText()).put("notes", "Seal intact")
                .put("reading", "0.125").put("latitude", "9.03").put("longitude", "38.74")
                .put("unitId", unit).put("serialNumber", "A100").put("measuredAt", Instant.now().minusSeconds(1).toString());
        body.putArray("photoUris").add(upload(MANAGER));
        send(TECH, field + "/submit", body).andExpect(status().isNotFound());
        body.putArray("photoUris").add(upload(TECH));
        send(TECH, field + "/submit", body.deepCopy().put("serialNumber", "wrong")).andExpect(status().isConflict());
        String rejected = submit(field, body);
        assertThat(submit(field, body)).isEqualTo(rejected);
        send(TECH, field + "/submit", body.deepCopy().put("notes", "changed")).andExpect(status().isConflict());
        String reviews = PORTAL + "work-reviews";
        String decision = reviews + "/" + rejected + "/decision";
        as("other-customer", get(reviews)).andExpect(jsonPath("$.totalElements").value(0));
        as("other-customer", get(reviews + "/" + rejected + "/photos/0")).andExpect(status().isNotFound());
        send("other-customer", decision, Map.of("approve", true)).andExpect(status().isNotFound());
        mvc.perform(get(reviews).with(user(OWNER)).header("X-Tenant-ID", UUID.randomUUID())).andExpect(status().isForbidden());
        as(OWNER, get(reviews + "/" + rejected + "/photos/0")).andExpect(status().isOk());
        send(OWNER, decision, Map.of("approve", false)).andExpect(status().isBadRequest());
        send(OWNER, decision, Map.of("approve", false, "reason", "Check seal"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        send(OWNER, decision, Map.of("approve", true)).andExpect(status().isConflict());
        as(TECH, get(field)).andExpect(jsonPath("$.reason").value("Check seal"));
        String id = submit(field, body.put("operationId", UUID.randomUUID().toString()).put("notes", "Seal rechecked"));
        String process = "/api/v1/maintenance/work-orders/" + order + "/field-review/" + id + "/process";
        as(MANAGER, post(process)).andExpect(status().isConflict());
        send(OWNER, reviews + "/" + id + "/decision", Map.of("approve", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        as(OWNER, get(PORTAL + "meters")).andExpect(jsonPath("$.content[0].meter").doesNotExist());
        as(TECH, post(process)).andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            as(MANAGER, post(process)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSED"))
                    .andExpect(jsonPath("$.readingStatus").isNotEmpty());
        }
        as(OWNER, get(PORTAL + "meters")).andExpect(jsonPath("$.content[0].meter.serialNumber").value("A100"));
        as(TECH, get(path)).andExpect(jsonPath("$.status").value("COMPLETED"));
        as(MANAGER, get("/api/v1/inventory/serials/" + unit)).andExpect(jsonPath("$.status").value("INSTALLED"));
        JsonNode materials = result(as(MANAGER, get("/api/v1/inventory/customer-materials")
                .queryParam("serviceConnectionId", connection)), 200).path("content");
        assertThat(materials).isNotEmpty();
        assertThat(materials.get(0).path("itemCode").asText()).isEqualTo("MTR");
        assertThat(materials.get(0).path("itemName").asText()).isEqualTo("Meter");
        assertThat(materials.get(0).path("serialNumber").asText()).isEqualTo("A100");
        assertThat(materials.get(0).path("connectionNumber").asText()).isEqualTo("W-1");
    }

    private String submit(String field, ObjectNode body) throws Exception {
        var review = result(send(TECH, field + "/submit", body), 200);
        assertThat(review.path("status").asText()).isEqualTo("PENDING_REVIEW");
        return review.path("id").asText();
    }

    private String upload(String actor) throws Exception {
        var file = new MockMultipartFile("file", "site.png", "image/png", java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="));
        return result(as(actor, multipart("/api/v1/files").file(file)), 201).path("storageUri").asText();
    }

    private void moveMeterToTechnicianCustody(UUID technicianId, String organizationUnitId, UUID unitId) {
        TenantContext.setTenantId(tenant);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(MANAGER, null, java.util.List.of()));
        try {
            var custody = custodyStockLocationService.ensureCustodyLocation(
                    UUID.fromString(organizationUnitId), technicianId);
            inventorySerialUnitService.transfer(unitId, custody.getId(), "FIELD-TEST-CUSTODY");
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    private UUID member(String name, String role) {
        UUID id = users.findOrCreate(name, name + "@example.test", name).getId();
        memberships.grantMembership(tenant, id, role);
        return id;
    }

    private void grant(UUID userId, String... codes) {
        TenantContext.setTenantId(tenant);
        try {
            transactions.executeWithoutResult(tx -> {
                database.setLocalTenant(tenant);
                String key = "R_" + userId;
                UUID role = roles.createCustomRole(tenant, key, key, null).getId();
                roles.assignInitialRoleByCode(tenant, userId, key);
                for (var code : codes) {
                    jdbc.update("INSERT INTO role_permissions (role_id, permission_id) SELECT ?, id FROM permissions WHERE code=?",
                            role, code);
                }
            });
        } finally {
            TenantContext.clear();
        }
    }

    private String link(UUID actor, String number) throws Exception {
        var id = create("customers", Map.of("customerNumber", "CU-" + number,
                "customerType", "INDIVIDUAL", "fullName", "Customer " + number));
        create("customers/" + id + "/user-links", Map.of("userId", actor));
        return id;
    }

    private String create(String resource, Map<String, ?> data) throws Exception {
        return result(send(MANAGER, "/api/v1/" + resource, data), 201).path("id").asText();
    }

    private JsonNode result(ResultActions result, int statusCode) throws Exception {
        return json.readTree(result.andExpect(status().is(statusCode)).andReturn().getResponse().getContentAsByteArray());
    }

    private ResultActions send(String actor, String path, Object body) throws Exception {
        return as(actor, post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private ResultActions as(String actor, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(actor)).header("X-Tenant-ID", tenant).with(csrf()));
    }
}
