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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ManualMeterReadingIntegrationTest extends PostgresIntegrationTest {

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
    private UUID deviceId;
    private String externalDeviceId;
    private String submitterPrincipal;
    private String approverPrincipal;
    private String evidenceUri;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Manual Tenant", "TEN-MAN-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Manual Tenant", "TEN-MANB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        submitterPrincipal = "man-sub-" + UUID.randomUUID().toString().substring(0, 6);
        approverPrincipal = "man-app-" + UUID.randomUUID().toString().substring(0, 6);
        var submitter = userIdentityService.findOrCreate(submitterPrincipal, submitterPrincipal + "@example.com", "Submitter");
        var approver = userIdentityService.findOrCreate(approverPrincipal, approverPrincipal + "@example.com", "Approver");
        tenantMembershipService.grantMembership(tenantId, submitter.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, approver.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        externalDeviceId = "DEV-MAN-" + UUID.randomUUID().toString().substring(0, 6);
        MvcResult createdDevice = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceModelId":"%s","serialNumber":"SN-MAN-1","externalDeviceId":"%s"}
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(createdDevice.getResponse().getContentAsString()).get("id").asText());

        // Baseline reading at 10.0 m3
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "man-base-1",
                                  "measuredAt": "2026-06-01T08:00:00Z",
                                  "readingValue": 10.0,
                                  "readingUnit": "m3"
                                }
                                """,
                                externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        byte[] jpeg = new byte[16];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        jpeg[2] = (byte) 0xff;
        jpeg[3] = (byte) 0xdb;
        MockMultipartFile photo = new MockMultipartFile("file", "meter-photo.jpg", "image/jpeg", jpeg);
        MvcResult upload = mockMvc.perform(multipart("/api/v1/files")
                        .file(photo)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        evidenceUri = objectMapper.readTree(upload.getResponse().getContentAsString()).get("storageUri").asText();
        assertThat(evidenceUri).startsWith("aquasense-file://");
    }

    @Test
    void submitsManualReadingDirectlyWhenApprovalDisabled() throws Exception {
        MvcResult submitted = mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "readingValue": 15.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-06-01T12:00:00Z",
                                  "evidenceStorageUri": "%s",
                                  "evidenceNotes": "Field register photo"
                                }
                                """,
                                deviceId, evidenceUri))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(submitted.getResponse().getContentAsString());
        assertThat(body.get("approvalStatus").asText()).isEqualTo("APPROVED");
        assertThat(body.get("validationStatus").asText()).isEqualTo("VALIDATED");
        assertThat(body.get("evidenceStorageUri").asText()).isEqualTo(evidenceUri);

        // Included in consumption totals (15.0 - 10.0 = 5.0)
        MvcResult totals = mockMvc.perform(get("/api/v1/telemetry/consumption-totals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-02T00:00:00Z")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new BigDecimal(objectMapper.readTree(totals.getResponse().getContentAsString())
                        .get("billableConsumption")
                        .asText()))
                .isEqualByComparingTo("5.0");
    }

    @Test
    void enforcesPendingApprovalMakerCheckerRejectionAndTenantIsolation() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "settings": {
                                    "general": {
                                      "manualReadingsRequireApproval": true
                                    }
                                  }
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        // Submit pending reading
        MvcResult submitted = mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "readingValue": 20.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-06-01T12:00:00Z",
                                  "evidenceStorageUri": "%s",
                                  "evidenceNotes": "Needs supervisor review"
                                }
                                """,
                                deviceId, evidenceUri))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode pendingBody = objectMapper.readTree(submitted.getResponse().getContentAsString());
        UUID submissionId = UUID.fromString(pendingBody.get("id").asText());
        assertThat(pendingBody.get("approvalStatus").asText()).isEqualTo("PENDING");
        assertThat(pendingBody.get("validationStatus").asText()).isEqualTo("PENDING");

        // Pending reading MUST NOT count in consumption totals yet
        MvcResult pendingTotals = mockMvc.perform(get("/api/v1/telemetry/consumption-totals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-02T00:00:00Z")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new BigDecimal(objectMapper.readTree(pendingTotals.getResponse().getContentAsString())
                        .get("billableConsumption")
                        .asText()))
                .isEqualByComparingTo("0");

        // Self-approval is blocked (409)
        mockMvc.perform(post("/api/v1/telemetry/manual-readings/{id}/approve", submissionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Self check\"}")
                        .with(csrf()))
                .andExpect(status().isConflict());

        // Cross-tenant approval is blocked (404)
        mockMvc.perform(post("/api/v1/telemetry/manual-readings/{id}/approve", submissionId)
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Cross tenant\"}")
                        .with(csrf()))
                .andExpect(status().isNotFound());

        // Different approver approves -> VALIDATED & included in consumption totals (20 - 10 = 10)
        MvcResult approved = mockMvc.perform(post("/api/v1/telemetry/manual-readings/{id}/approve", submissionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, approverPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Verified against photo\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(approved.getResponse().getContentAsString()).get("approvalStatus").asText())
                .isEqualTo("APPROVED");

        MvcResult approvedTotals = mockMvc.perform(get("/api/v1/telemetry/consumption-totals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-02T00:00:00Z")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, approverPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new BigDecimal(objectMapper.readTree(approvedTotals.getResponse().getContentAsString())
                        .get("billableConsumption")
                        .asText()))
                .isEqualByComparingTo("10.0");

        // Second submission rejected by approver -> excluded from totals
        MvcResult secondSub = mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "readingValue": 99.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-06-01T14:00:00Z",
                                  "evidenceStorageUri": "%s",
                                  "evidenceNotes": "Typo reading"
                                }
                                """,
                                deviceId, evidenceUri))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID secondId = UUID.fromString(
                objectMapper.readTree(secondSub.getResponse().getContentAsString()).get("id").asText());

        MvcResult rejected = mockMvc.perform(post("/api/v1/telemetry/manual-readings/{id}/reject", secondId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, approverPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNotes\":\"Blurry photo\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(rejected.getResponse().getContentAsString()).get("approvalStatus").asText())
                .isEqualTo("REJECTED");

        // Non-existent / cross-tenant file URI cannot be attached as evidence
        mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, submitterPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "readingValue": 22.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-06-01T15:00:00Z",
                                  "evidenceStorageUri": "aquasense-file://%s"
                                }
                                """,
                                deviceId, UUID.randomUUID()))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }
}
