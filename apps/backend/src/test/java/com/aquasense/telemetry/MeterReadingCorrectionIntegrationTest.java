package com.aquasense.telemetry;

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

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeterReadingCorrectionIntegrationTest extends PostgresIntegrationTest {

    private static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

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
    private UUID readingId;
    private UUID actorUserId;
    private String actorPrincipal;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Correction Tenant", "TEN-COR-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Correction Tenant", "TEN-CORB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var actor = userIdentityService.findOrCreate("cor-admin", "cor@example.com", "Correction Admin");
        actorUserId = actor.getId();
        actorPrincipal = "cor-admin";
        tenantMembershipService.grantMembership(tenantId, actorUserId, AuthorizationService.ROLE_TENANT_ADMIN);

        String externalDeviceId = "DEV-COR-" + UUID.randomUUID().toString().substring(0, 6);
        mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceModelId":"%s","serialNumber":"SN-COR-1","externalDeviceId":"%s"}
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult ingest = mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "cor-msg-1",
                                  "measuredAt": "2026-06-01T10:00:00Z",
                                  "readingValue": 10.0,
                                  "readingUnit": "m3"
                                }
                                """,
                                externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        readingId = UUID.fromString(
                objectMapper.readTree(ingest.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void correctsReadingWithProvenanceAndEnforcesTenantIsolation() throws Exception {
        MvcResult corrected = mockMvc.perform(post("/api/v1/telemetry/readings/{id}/correct", readingId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, actorPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "correctedValue": 12.5,
                                  "correctedUnit": "m3",
                                  "reason": "Verified register photo",
                                  "calculationVersion": "v2"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(corrected.getResponse().getContentAsString());
        assertThat(json.get("reading").get("validationStatus").asText()).isEqualTo("CORRECTED");
        assertThat(new BigDecimal(json.get("reading").get("readingValue").asText())).isEqualByComparingTo("12.5");
        assertThat(json.get("reading").get("calculationVersion").asText()).isEqualTo("v2");

        JsonNode corr = json.get("correction");
        assertThat(new BigDecimal(corr.get("originalValue").asText())).isEqualByComparingTo("10.0");
        assertThat(new BigDecimal(corr.get("correctedValue").asText())).isEqualByComparingTo("12.5");
        assertThat(corr.get("reason").asText()).isEqualTo("Verified register photo");
        assertThat(corr.get("actorUserId").asText()).isEqualTo(actorUserId.toString());
        assertThat(corr.get("calculationVersion").asText()).isEqualTo("v2");

        // History endpoint returns the correction
        MvcResult history = mockMvc.perform(get("/api/v1/telemetry/readings/{id}/corrections", readingId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, actorPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(history.getResponse().getContentAsString())).hasSize(1);

        // Negative value rejected
        mockMvc.perform(post("/api/v1/telemetry/readings/{id}/correct", readingId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, actorPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"correctedValue":-1,"reason":"Invalid"}
                                """)
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        // Cross-tenant denied
        mockMvc.perform(get("/api/v1/telemetry/readings/{id}/corrections", readingId)
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isNotFound());
    }
}
