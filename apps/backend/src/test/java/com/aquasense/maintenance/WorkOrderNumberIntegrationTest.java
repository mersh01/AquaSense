package com.aquasense.maintenance;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkOrderNumberIntegrationTest extends PostgresIntegrationTest {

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

    @Test
    void assignsSequentialNumbersPerTenantAndKeepsThemUniqueUnderConcurrency() throws Exception {
        Fixture first = fixture("A");
        Fixture second = fixture("B");
        String year = String.valueOf(Year.now(ZoneOffset.UTC).getValue());

        JsonNode firstOrder = createWorkOrder(first, createRequest(first));
        JsonNode secondOrder = createWorkOrder(first, createRequest(first));
        JsonNode otherTenantOrder = createWorkOrder(second, createRequest(second));

        assertThat(firstOrder.get("number").asText()).isEqualTo("WO-" + year + "-00001");
        assertThat(secondOrder.get("number").asText()).isEqualTo("WO-" + year + "-00002");
        assertThat(otherTenantOrder.get("number").asText()).isEqualTo("WO-" + year + "-00001");
        assertThat(firstOrder.get("issueType").asText()).isEqualTo("LEAK");
        assertThat(firstOrder.get("connectionAddress").asText()).isEqualTo("9 Number St");

        List<UUID> requestIds = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            requestIds.add(createRequest(first));
        }
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = requestIds.stream()
                    .map(requestId -> executor.submit(() -> {
                        assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                        return createWorkOrder(first, requestId).get("number").asText();
                    }))
                    .toList();
            start.countDown();
            Set<String> numbers = futures.stream()
                    .map(future -> {
                        try {
                            return future.get(30, TimeUnit.SECONDS);
                        } catch (Exception ex) {
                            throw new IllegalStateException(ex);
                        }
                    })
                    .collect(Collectors.toSet());
            assertThat(numbers).hasSize(4);
            assertThat(numbers).allMatch(number -> number.matches("WO-" + year + "-\\d{5}"));
        }
    }

    private Fixture fixture(String tag) throws Exception {
        UUID tenantId = tenantManagementService
                .create("Number Tenant " + tag, "TEN-WON-" + tag + "-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        String principal = "won-" + tag.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        var admin = userIdentityService.findOrCreate(principal, principal + "@example.com", "Number Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createdId(postJson(tenantId, principal, "/api/v1/organization-levels", """
                {"name":"Zone","code":"ZONE","depth":1,"allowedParentLevelIds":[]}
                """));
        UUID unitId = createdId(postJson(tenantId, principal, "/api/v1/organization-units", """
                {"name":"North","code":"NORTH","levelId":"%s","status":"ACTIVE"}
                """.formatted(levelId)));
        UUID customerId = createdId(postJson(tenantId, principal, "/api/v1/customers", """
                {"customerNumber":"CUS-%s","customerType":"INDIVIDUAL","fullName":"Number Customer"}
                """.formatted(tag)));
        MvcResult accounts = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, principal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper.readTree(accounts.getResponse().getContentAsString()).get(0).get("id").asText());
        UUID connectionId = createdId(postJson(tenantId, principal, "/api/v1/service-connections", """
                {
                  "customerId":"%s",
                  "accountId":"%s",
                  "organizationUnitId":"%s",
                  "connectionNumber":"CONN-%s",
                  "serviceType":"POTABLE_WATER",
                  "serviceAddress":"9 Number St"
                }
                """.formatted(customerId, accountId, unitId, tag)));
        return new Fixture(tenantId, principal, connectionId);
    }

    private UUID createRequest(Fixture fixture) throws Exception {
        return createdId(postJson(fixture.tenantId(), fixture.principal(), "/api/v1/maintenance/requests", """
                {
                  "serviceConnectionId":"%s",
                  "issueType":"LEAK",
                  "description":"Numbered leak",
                  "priority":"NORMAL"
                }
                """.formatted(fixture.connectionId())));
    }

    private JsonNode createWorkOrder(Fixture fixture, UUID requestId) throws Exception {
        MvcResult result = postJson(fixture.tenantId(), fixture.principal(), "/api/v1/maintenance/work-orders", """
                {"maintenanceRequestId":"%s"}
                """.formatted(requestId));
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private MvcResult postJson(UUID tenantId, String principal, String path, String body) throws Exception {
        return mockMvc.perform(post(path)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, principal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private UUID createdId(MvcResult result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private record Fixture(UUID tenantId, String principal, UUID connectionId) {}
}
