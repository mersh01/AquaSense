package com.aquasense.portal;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.aquasense.support.TenantTestAuthentication.memberOfTenant;
import static com.aquasense.support.TenantTestAuthentication.withTenantHeader;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerPortalMobileIntegrationTest extends PostgresIntegrationTest {

    private static final String ROOT = "/api/v1/me/portal/";
    private static final String PRINCIPAL = "portal-mobile-linked";
    private static final String DECIMAL = "application/vnd.aquasense.decimal+json";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TenantManagementService tenants;
    @Autowired private TenantMembershipService memberships;
    @Autowired private AuthorizationService authorization;
    @Autowired private UserIdentityService users;
    @Autowired private PaymentTransactionRepository payments;
    private UUID tenant;
    private UUID actor;
    private String unit;

    @Test
    void linkedCustomerSeesOnlyOwnMeterAndPaymentsAndCannotEscalateContactRights() throws Exception {
        tenant = tenants.create("Mobile portal", "MOB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        authorization.bootstrapTenantRoles(tenant);
        actor = users.findOrCreate(PRINCIPAL, "portal-mobile@example.com", "Portal Mobile").getId();
        memberships.grantMembership(tenant, actor, AuthorizationService.ROLE_CUSTOMER_PORTAL);
        String level = create("organization-levels",
                Map.of("name", "Area", "code", "AREA", "depth", 1, "allowedParentLevelIds", java.util.List.of()));
        unit = create("organization-units", Map.of("name", "Central", "code", "CTR", "levelId", level, "status", "ACTIVE"));
        String own = customer("A");
        String other = customer("B");
        String ownConnection = connection(own, "SC-A");
        String otherConnection = connection(other, "SC-B");
        String external = "MOB-" + UUID.randomUUID();
        String device = create("devices", Map.of(
                "deviceModelId", "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "serialNumber", "SERIAL-A",
                "externalDeviceId", external));
        create("device-installations", Map.of("serviceConnectionId", ownConnection, "deviceId", device));
        for (int value : new int[] {11, 18}) {
            create("telemetry/readings", Map.of("externalDeviceId", external, "messageId", "mobile-" + value,
                    "measuredAt", Instant.now().toString(), "readingValue", value, "readingUnit", "m3"));
        }
        payment(own, "OWN-1");
        payment(own, "OWN-2");
        payment(other, "PRIVATE");
        for (String resource : new String[] {"meters", "payments"}) {
            mvc.perform(linked(resource)).andExpect(status().isForbidden());
        }
        create("customers/" + own + "/user-links", Map.of("userId", actor));
        for (String resource : new String[] {"meters", "payments"}) {
            mvc.perform(get(ROOT + resource).with(user(PRINCIPAL)).with(withTenantHeader(UUID.randomUUID())))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(linked("meters").param("customerId", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].connection.id").value(ownConnection))
                .andExpect(jsonPath("$.content[0].meter.serialNumber").value("SERIAL-A"))
                .andExpect(jsonPath("$.content[0].meter.installedAt").isNotEmpty())
                .andExpect(jsonPath("$.content[0].meter.notes").doesNotExist());
        mvc.perform(linked("meters/" + otherConnection + "/usage")).andExpect(status().isNotFound());
        mvc.perform(linked("meters/" + ownConnection + "/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latest.readingValue").value("18.000000"))
                .andExpect(jsonPath("$.latest.readingUnit").value("m3"))
                .andExpect(jsonPath("$.consumption.billableConsumption").value("7.000000"))
                .andExpect(jsonPath("$.latest.rawPayload").doesNotExist());
        JsonNode first = paymentPage(0);
        JsonNode second = paymentPage(1);
        assertThat(first.path("providerReference").asText()).startsWith("OWN-");
        assertThat(second.path("providerReference").asText()).startsWith("OWN-");
        assertThat(first.path("id")).isNotEqualTo(second.path("id"));

        // Portal contact editing is a dedicated permission, not general customer administration.
        TenantContext.setTenantId(tenant);
        try {
            assertThat(authorization.userHasPermission(actor, tenant, "portal.account.self.contact")).isTrue();
            assertThat(authorization.userHasPermission(actor, tenant, "customer.update")).isFalse();
        } finally {
            TenantContext.clear();
        }
        mvc.perform(contact().with(user(PRINCIPAL)).content("{\"phone\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(contact().with(user(PRINCIPAL))
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(linked("account")).andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.email").value("new@example.com"))
                .andExpect(jsonPath("$.customer.fullName").value("Customer A"));
        mvc.perform(delete("/api/v1/customers/{id}/user-links/{user}", own, actor)
                        .with(memberOfTenant(tenant)).with(withTenantHeader(tenant)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(contact().with(user(PRINCIPAL)).content("{\"phone\":\"+251911111111\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(linked("payments")).andExpect(status().isForbidden());
    }

    private JsonNode paymentPage(int page) throws Exception {
        var result = mvc.perform(linked("payments").param("page", Integer.toString(page)).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].amount").value("123.45"))
                .andExpect(jsonPath("$.content[0].status").value("VERIFIED"))
                .andExpect(jsonPath("$.content[0].idempotencyKey").doesNotExist())
                .andExpect(jsonPath("$.content[0].recordedByUserId").doesNotExist())
                .andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("content").get(0);
    }

    private MockHttpServletRequestBuilder linked(String path) {
        return get(ROOT + path).with(user(PRINCIPAL)).with(withTenantHeader(tenant)).accept(DECIMAL);
    }

    private MockHttpServletRequestBuilder contact() {
        return patch(ROOT + "account/contact").with(withTenantHeader(tenant)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON);
    }

    private String customer(String name) throws Exception {
        return create("customers", Map.of("customerNumber", "CUS-" + name, "customerType", "INDIVIDUAL",
                "fullName", "Customer " + name));
    }

    private String connection(String customer, String number) throws Exception {
        var result = mvc.perform(get("/api/v1/customers/{id}/accounts", customer)
                        .with(memberOfTenant(tenant)).with(withTenantHeader(tenant)))
                .andExpect(status().isOk()).andReturn();
        String account = mapper.readTree(result.getResponse().getContentAsString()).get(0).path("id").asText();
        return create("service-connections", Map.of("customerId", customer, "accountId", account,
                "organizationUnitId", unit, "connectionNumber", number, "serviceType", "POTABLE_WATER"));
    }

    private String create(String path, Map<String, ?> data) throws Exception {
        var result = mvc.perform(post("/api/v1/" + path).with(memberOfTenant(tenant)).with(withTenantHeader(tenant))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(data)))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).path("id").asText();
    }

    private void payment(String customer, String reference) {
        TenantContext.setTenantId(tenant);
        try {
            var row = new PaymentTransactionEntity();
            row.setTenantId(tenant);
            row.setCustomerId(UUID.fromString(customer));
            row.setRecordedByUserId(actor);
            row.setAmount(new BigDecimal("123.45"));
            row.setCurrencyCode("ETB");
            row.setProvider("TEST");
            row.setProviderReference(reference);
            row.setIdempotencyKey("test-" + reference);
            row.setStatus(PaymentTransactionEntity.STATUS_VERIFIED);
            row.setReceivedAt(Instant.now());
            row.setVerifiedAt(Instant.now());
            payments.saveAndFlush(row);
        } finally {
            TenantContext.clear();
        }
    }
}
