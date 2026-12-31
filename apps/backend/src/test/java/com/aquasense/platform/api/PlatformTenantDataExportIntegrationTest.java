package com.aquasense.platform.api;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.PlatformTenantLifecycleService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.InventoryCustodyTestSupport;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformTenantDataExportIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_DEVICE_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private PlatformTenantLifecycleService platformTenantLifecycleService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;
    private UUID customerId;
    private UUID accountId;
    private UUID connectionId;
    private UUID deviceId;
    private UUID orgUnitId;
    private UUID supportTicketId;
    private UUID geographicAssetId;
    private UUID workOrderId;
    private UUID exportStockItemId;
    private UUID exportStockLocationId;
    private UUID exportCustodyLocationId;
    private UUID exportCustodyHolderId;
    private UUID supportTicketAssigneeId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Export Utility",
                        "TEN-EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var assignee = userIdentityService.findOrCreate(
                "exp-ticket-agent", "exp-ticket-agent@example.com", "Export Ticket Agent");
        supportTicketAssigneeId = assignee.getId();
        tenantMembershipService.grantMembership(
                tenantId, supportTicketAssigneeId, AuthorizationService.ROLE_TENANT_ADMIN);
        var custodyHolder = userIdentityService.findOrCreate(
                "exp-custody-holder", "exp-custody-holder@example.com", "Export Custody Holder");
        exportCustodyHolderId = custodyHolder.getId();
        tenantMembershipService.grantMembership(
                tenantId, exportCustodyHolderId, AuthorizationService.ROLE_TENANT_MEMBER);
        userIdentityService.findOrCreate(
                "exp-material-approver", "exp-material-approver@example.com", "Export Material Approver");
        tenantMembershipService.grantMembership(
                tenantId,
                userIdentityService
                        .findOrCreate(
                                "exp-material-approver",
                                "exp-material-approver@example.com",
                                "Export Material Approver")
                        .getId(),
                AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Woreda",
                                  "code": "WORD",
                                  "depth": 2,
                                  "allowedParentLevelIds": ["%s"]
                                }
                                """
                                .formatted(levelId)))
                .andExpect(status().isCreated());

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-EXP",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Export Customer"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Export Unit",
                                  "code": "EXP-UNIT",
                                  "levelId": "%s",
                                  "status": "ACTIVE"
                                }
                                """
                                .formatted(levelId)))
                .andExpect(status().isCreated())
                .andReturn();
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-EXP",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """
                                .formatted(customerId, accountId, orgUnitId)))
                .andExpect(status().isCreated())
                .andReturn();
        connectionId = UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "connectionStatusChangesRequireApproval": true,
                                      "paymentSandboxCallbackSecret": "%s"
                                    }
                                  }
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","notes":"Export pending status workflow"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/customers/{customerId}/accounts/{accountId}", customerId, accountId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"billingCustomerClass": "RESIDENTIAL"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/service-connections/{id}/service-location", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 9.032,
                                  "longitude": 38.746,
                                  "locationSource": "FIELD_SURVEY",
                                  "accuracyMeters": 3.5
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/maintenance/preventive-schedules")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "serviceConnectionId": "%s",
                                  "organizationUnitId": "%s",
                                  "title": "Export preventive schedule",
                                  "intervalDays": 90,
                                  "firstDueAt": "%s"
                                }
                                """
                                .formatted(
                                        connectionId,
                                        orgUnitId,
                                        Instant.now().plus(90, ChronoUnit.DAYS).toString())))
                .andExpect(status().isCreated());

        MvcResult maintenanceRequest = mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "serviceConnectionId": "%s",
                                  "issueType": "LEAK",
                                  "description": "Export bundle maintenance request",
                                  "priority": "NORMAL"
                                }
                                """
                                .formatted(connectionId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID maintenanceRequestId = UUID.fromString(objectMapper
                .readTree(maintenanceRequest.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult workOrder = mockMvc.perform(post("/api/v1/maintenance/work-orders")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maintenanceRequestId": "%s",
                                  "notes": "Export bundle work order"
                                }
                                """
                                .formatted(maintenanceRequestId)))
                .andExpect(status().isCreated())
                .andReturn();
        workOrderId = UUID.fromString(objectMapper
                .readTree(workOrder.getResponse().getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/assignment", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignedTo":"%s"}
                                """
                                .formatted(exportCustodyHolderId)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/site-location", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 9.030,
                                  "longitude": 38.744,
                                  "locationSource": "FIELD_SURVEY",
                                  "accuracyMeters": 5.0
                                }
                                """))
                .andExpect(status().isOk());

        MvcResult ticket = mockMvc.perform(post("/api/v1/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "serviceConnectionId": "%s",
                                  "category": "BILLING",
                                  "subject": "Export ticket",
                                  "description": "Included in tenant export bundle",
                                  "priority": "NORMAL"
                                }
                                """
                                .formatted(customerId, connectionId)))
                .andExpect(status().isCreated())
                .andReturn();
        supportTicketId = UUID.fromString(objectMapper
                .readTree(ticket.getResponse().getContentAsString())
                .get("id")
                .asText());

        mockMvc.perform(patch("/api/v1/support/tickets/{id}/assignment", supportTicketId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignedTo": "%s"}
                                """
                                .formatted(supportTicketAssigneeId)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/support/tickets/{id}/status", supportTicketId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "RESOLVED", "notes": "Export bundle ticket resolved"}
                                """))
                .andExpect(status().isOk());

        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-EXP-1",
                                  "externalDeviceId": "mqtt/exp/device-1"
                                }
                                """
                                .formatted(SEED_DEVICE_MODEL_ID)))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """
                                .formatted(deviceId, connectionId)))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/v1/devices/{id}/install-location", deviceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 9.031,
                                  "longitude": 38.745,
                                  "locationSource": "FIELD_SURVEY",
                                  "accuracyMeters": 4.0
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/devices/{id}/credentials", deviceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult gisAsset = mockMvc.perform(post("/api/v1/gis/assets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "assetType": "METER",
                                  "name": "Export GIS asset",
                                  "geometryType": "POINT",
                                  "latitude": 9.032,
                                  "longitude": 38.746,
                                  "locationSource": "GPS",
                                  "accuracyMeters": 6.0
                                }
                                """
                                .formatted(orgUnitId)))
                .andExpect(status().isCreated())
                .andReturn();
        geographicAssetId = UUID.fromString(objectMapper
                .readTree(gisAsset.getResponse().getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(post("/api/v1/gis/service-boundaries")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "Export service boundary",
                                  "boundaryGeojson": {
                                    "type": "Polygon",
                                    "coordinates": [[[38.74,9.03],[38.75,9.03],[38.75,9.04],[38.74,9.04],[38.74,9.03]]]
                                  }
                                }
                                """
                                .formatted(orgUnitId)))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/v1/gis/assets/{id}/location", geographicAssetId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 9.033,
                                  "longitude": 38.747,
                                  "locationSource": "FIELD_SURVEY",
                                  "accuracyMeters": 2.0,
                                  "changeKind": "UPDATE",
                                  "notes": "Export bundle location update"
                                }
                                """))
                .andExpect(status().isOk());

        MvcResult alert = mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "alertType": "HIGH_CONSUMPTION",
                                  "severity": "LOW",
                                  "dedupeKey": "export-alert-1",
                                  "title": "Export bundle alert",
                                  "description": "Included in tenant export"
                                }
                                """
                                .formatted(orgUnitId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID exportAlertId = UUID.fromString(objectMapper
                .readTree(alert.getResponse().getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(post("/api/v1/alerts/{id}/acknowledge", exportAlertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Export bundle acknowledge\"}"))
                .andExpect(status().isOk());

        seedStockCountForExport();
        seedWorkOrderEvidenceForExport();
        seedSerialInventoryUnitForExport();
        String exportEvidenceUri = seedStoredFileForExport();
        seedInvoiceAndPaymentForExport();
        seedManualMeterReadingForExport(exportEvidenceUri);
        platformTenantLifecycleService.requestSuspend(tenantId, "export-test-lifecycle-seed");
    }

    private String seedStoredFileForExport() throws Exception {
        byte[] jpeg = new byte[16];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        jpeg[2] = (byte) 0xff;
        jpeg[3] = (byte) 0xdb;
        MockMultipartFile file = new MockMultipartFile("file", "export-evidence.jpg", "image/jpeg", jpeg);
        MvcResult upload = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(upload.getResponse().getContentAsString()).get("storageUri").asText();
    }

    private void seedManualMeterReadingForExport(String evidenceUri) throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "readingValue": 11.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-07-25T10:00:00Z",
                                  "evidenceStorageUri": "%s",
                                  "evidenceNotes": "Export bundle manual reading"
                                }
                                """
                                .formatted(deviceId, evidenceUri)))
                .andExpect(status().isCreated());
    }

    private void seedSerialInventoryUnitForExport() throws Exception {
        MvcResult serialItem = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "EXP-SERIAL-ITEM",
                                  "name": "Export serial-tracked meter",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": true,
                                  "minimumStock": 0
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID serialItemId = UUID.fromString(
                objectMapper.readTree(serialItem.getResponse().getContentAsString()).get("id").asText());

        MvcResult serialLocation = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "Export serial store",
                                  "code": "EXP-SRL"
                                }
                                """
                                .formatted(orgUnitId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID serialLocationId = UUID.fromString(
                objectMapper.readTree(serialLocation.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/serials")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "serialNumber": "EXP-SN-1",
                                  "referenceNumber": "EXP-SERIAL-GRN"
                                }
                                """
                                .formatted(serialItemId, serialLocationId)))
                .andExpect(status().isCreated());
    }

    private void seedStockCountForExport() throws Exception {
        MvcResult item = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "EXP-ITEM-1",
                                  "name": "Export count item",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": false,
                                  "minimumStock": 0
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        exportStockItemId = UUID.fromString(
                objectMapper.readTree(item.getResponse().getContentAsString()).get("id").asText());

        MvcResult location = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "Export warehouse",
                                  "code": "EXP-WH"
                                }
                                """
                                .formatted(orgUnitId)))
                .andExpect(status().isCreated())
                .andReturn();
        exportStockLocationId = UUID.fromString(
                objectMapper.readTree(location.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 10,
                                  "referenceNumber": "EXP-RECEIPT-1"
                                }
                                """
                                .formatted(exportStockItemId, exportStockLocationId)))
                .andExpect(status().isCreated());

        exportCustodyLocationId = InventoryCustodyTestSupport.fundCustodyFromWarehouse(
                mockMvc,
                objectMapper,
                tenantId,
                "exp-ticket-agent",
                "exp-material-approver",
                "exp-custody-holder",
                exportCustodyHolderId,
                orgUnitId,
                exportStockLocationId,
                exportStockItemId,
                5,
                "export-custody");

        MvcResult session = mockMvc.perform(post("/api/v1/inventory/stock-counts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"stockLocationId": "%s"}
                                """
                                .formatted(exportStockLocationId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID sessionId = UUID.fromString(
                objectMapper.readTree(session.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/stock-counts/{id}/lines", sessionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "countedQuantity": 9
                                }
                                """
                                .formatted(exportStockItemId)))
                .andExpect(status().isCreated());
    }

    private void seedWorkOrderEvidenceForExport() throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "exp-custody-holder"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inspectionNotes": "Export bundle field evidence",
                                  "photos": [{
                                    "storageUri": "s3://export/evidence-photo.jpg",
                                    "caption": "Export photo"
                                  }],
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000",
                                    "notes": "Export part used"
                                  }]
                                }
                                """
                                .formatted(exportStockItemId, exportCustodyLocationId)))
                .andExpect(status().isCreated());
    }

    private void seedInvoiceAndPaymentForExport() throws Exception {
        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Export billing period",
                                  "startDate": "2026-07-01",
                                  "endDate": "2026-07-31"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Export flat",
                                  "code": "EXP-FLAT",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 12.00,
                                  "fixedCharge": 1.00,
                                  "customerClass": "RESIDENTIAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID tariffPlanId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        MvcResult firstReading = mockMvc.perform(post("/api/v1/telemetry/simulator/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalDeviceId": "mqtt/exp/device-1",
                                  "messageId": "exp-read-1",
                                  "readingValue": 5,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-07-01T10:00:00Z"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID exportReadingId = UUID.fromString(objectMapper
                .readTree(firstReading.getResponse().getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(post("/api/v1/telemetry/readings/{id}/correct", exportReadingId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "correctedValue": 5.25,
                                  "correctedUnit": "m3",
                                  "reason": "Export bundle correction"
                                }
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/telemetry/simulator/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalDeviceId": "mqtt/exp/device-1",
                                  "messageId": "exp-read-2",
                                  "readingValue": 9,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-07-15T10:00:00Z"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalDeviceId": "mqtt/exp/device-1",
                                  "messageId": "exp-fail-1",
                                  "readingValue": -1,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-07-20T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest());

        MvcResult bulkJob = mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "pageSize": 50,
                                  "maxConnections": 100
                                }
                                """
                                .formatted(tariffPlanId, billingPeriodId)))
                .andExpect(status().isCreated())
                .andReturn();
        var bulkJobBody = objectMapper.readTree(bulkJob.getResponse().getContentAsString());
        assertThat(bulkJobBody.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(bulkJobBody.get("issuedCount").asInt()).isGreaterThanOrEqualTo(1);
        UUID bulkJobId = UUID.fromString(bulkJobBody.get("id").asText());

        MvcResult bulkResults = mockMvc.perform(get("/api/v1/billing/bulk-issuance-jobs/{id}/results", bulkJobId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var firstResult = objectMapper
                .readTree(bulkResults.getResponse().getContentAsString())
                .get("content")
                .get(0);
        UUID invoiceId = UUID.fromString(firstResult.get("invoiceId").asText());

        MvcResult issued = mockMvc.perform(get("/api/v1/billing/invoices/{invoiceId}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var invoice = objectMapper.readTree(issued.getResponse().getContentAsString());
        String totalAmount = invoice.get("totalAmount").asText();

        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "RCPT-EXP-1",
                                  "idempotencyKey": "exp-payment-1",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """
                                .formatted(customerId, totalAmount, invoiceId, totalAmount)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID paymentId = UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult statementBatch = mockMvc.perform(post("/api/v1/payments/reconciliation/statements")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "MANUAL",
                                  "statementReference": "STMT-EXP-1",
                                  "periodFrom": "2026-07-01",
                                  "periodTo": "2026-07-31",
                                  "lines": [
                                    {
                                      "providerReference": "RCPT-EXP-1",
                                      "amount": %s,
                                      "transactionAt": "2026-07-15T12:00:00Z"
                                    }
                                  ]
                                }
                                """
                                .formatted(totalAmount)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID batchId = UUID.fromString(objectMapper
                .readTree(statementBatch.getResponse().getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(post("/api/v1/payments/reconciliation/batches/{id}/match", batchId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/payments/{id}/reconcile", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reconciliationReference": "STMT-EXP-1",
                                  "notes": "Export bundle reconciliation"
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/payments/{id}/refunds", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 1.00,
                                  "reason": "Export bundle refund",
                                  "idempotencyKey": "exp-refund-1",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "reversedAmount": 1.00
                                    }
                                  ]
                                }
                                """
                                .formatted(invoiceId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/billing/invoices/{id}/adjustments", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "adjustmentType": "CREDIT",
                                  "amount": 1.00,
                                  "reason": "Export bundle adjustment"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/customers/{id}/user-links", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/support/tickets/{id}/links", supportTicketId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linkType": "INVOICE", "linkedEntityId": "%s"}
                                """
                                .formatted(invoiceId)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void platformOperatorCanDownloadTenantExportBundle() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/platform/tenants/{id}/export", tenantId))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("aquasense-tenant-")))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        assertThat(root.get("formatVersion").asInt()).isEqualTo(TenantDataExport.CURRENT_FORMAT_VERSION);
        assertThat(root.get("tenant").get("id").asText()).isEqualTo(tenantId.toString());
        assertThat(root.get("recordCounts").get("customers").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("customer_accounts").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("recordCounts").get("organization_levels").asLong()).isEqualTo(2);
        assertThat(root.get("recordCounts").get("organization_units").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("organization_level_rules").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("tenant_settings").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("settings").findValue("connectionStatusChangesRequireApproval").asBoolean()).isTrue();
        assertThat(root.findValue("paymentSandboxCallbackSecret")).isNull();
        assertThat(root.get("customers").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("customers").get("items").get(0).get("customerNumber").asText())
                .isEqualTo("CUS-EXP");
        assertThat(root.get("serviceConnections").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("serviceConnections").get("items").get(0).get("connectionNumber").asText())
                .isEqualTo("SC-EXP");
        assertThat(new java.math.BigDecimal(
                        root.get("serviceConnections").get("items").get(0).get("serviceLatitude").asText()))
                .isEqualByComparingTo("9.032");
        assertThat(root.get("serviceConnections").get("items").get(0).get("serviceLocationSource").asText())
                .isEqualTo("FIELD_SURVEY");
        assertThat(root.get("recordCounts").get("service_connections").asLong()).isEqualTo(1);
        assertThat(root.get("organizationLevels")).hasSize(2);
        assertThat(root.get("organizationLevelRules").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("devices").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("devices").get("items").get(0).get("serialNumber").asText()).isEqualTo("SN-EXP-1");
        assertThat(new java.math.BigDecimal(
                        root.get("devices").get("items").get(0).get("installLatitude").asText()))
                .isEqualByComparingTo("9.031");
        assertThat(root.get("devices").get("items").get(0).get("installLocationSource").asText())
                .isEqualTo("FIELD_SURVEY");
        assertThat(root.get("supportTickets").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("supportTickets").get("items").get(0).get("subject").asText())
                .isEqualTo("Export ticket");
        assertThat(root.get("supportTickets").get("items").get(0).get("status").asText()).isEqualTo("RESOLVED");
        assertThat(root.get("supportTickets").get("items").get(0).get("assignedTo").asText())
                .isEqualTo(supportTicketAssigneeId.toString());
        assertThat(root.get("supportTickets").get("items").get(0).get("resolvedAt")).isNotNull();
        assertThat(root.get("supportTickets").get("items").get(0).get("slaResolutionDueAt")).isNotNull();
        assertThat(root.get("deviceCredentials").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("deviceCredentials").get("items").get(0).get("deviceId").asText())
                .isEqualTo(deviceId.toString());
        assertThat(root.get("deviceCredentials").get("items").get(0).get("credentialType").asText())
                .isEqualTo("MQTT_PASSWORD");
        assertThat(root.get("deviceCredentials").get("items").get(0).get("revokedAt").isNull()).isTrue();
        assertThat(root.get("recordCounts").get("device_credentials").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("devices").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("support_tickets").asLong()).isEqualTo(1);
        assertThat(root.get("invoices").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("invoices").get("items").get(0).get("paidAmount").asText()).isNotEqualTo("0");
        assertThat(root.get("workOrders").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("workOrders").get("items").get(0).get("status").asText()).isEqualTo("ASSIGNED");
        assertThat(new java.math.BigDecimal(
                        root.get("workOrders").get("items").get(0).get("siteLatitude").asText()))
                .isEqualByComparingTo("9.030");
        assertThat(root.get("workOrders").get("items").get(0).get("siteLocationSource").asText())
                .isEqualTo("FIELD_SURVEY");
        assertThat(root.get("paymentTransactions").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("paymentTransactions").get("items").get(0).get("providerReference").asText())
                .isEqualTo("RCPT-EXP-1");
        assertThat(root.get("recordCounts").get("invoices").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("work_orders").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("payment_transactions").asLong()).isEqualTo(1);
        assertThat(root.get("billingPeriods").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("billingBulkIssuanceJobs").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("billingBulkIssuanceJobs").get("items").get(0).get("status").asText())
                .isEqualTo("COMPLETED");
        assertThat(root.get("billingBulkIssuanceJobResults").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("billingBulkIssuanceJobResults").get("items").get(0).get("resultStatus").asText())
                .isEqualTo("ISSUED");
        assertThat(root.get("recordCounts").get("billing_bulk_issuance_jobs").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("billing_bulk_issuance_job_results").asLong())
                .isGreaterThanOrEqualTo(1);
        assertThat(root.get("billingPeriods").get("items").get(0).get("name").asText())
                .isEqualTo("Export billing period");
        assertThat(root.get("maintenanceRequests").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("maintenanceRequests").get("items").get(0).get("issueType").asText()).isEqualTo("LEAK");
        assertThat(root.get("recordCounts").get("billing_periods").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("maintenance_requests").asLong()).isEqualTo(1);
        assertThat(root.get("tariffPlans").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("tariffPlans").get("items").get(0).get("code").asText()).isEqualTo("EXP-FLAT");
        assertThat(root.get("tariffPlans").get("items").get(0).get("customerClass").asText())
                .isEqualTo("RESIDENTIAL");
        assertThat(root.get("customerAccounts").get("items").get(0).get("billingCustomerClass").asText())
                .isEqualTo("RESIDENTIAL");
        assertThat(root.get("customerAccountOwnershipHistory").get("totalCount").asInt())
                .isGreaterThanOrEqualTo(1);
        assertThat(root.get("recordCounts").get("customer_account_ownership_history").asLong())
                .isGreaterThanOrEqualTo(1);
        assertThat(root.get("serviceConnectionStatusChangeRequests").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("serviceConnectionStatusChangeRequests").get("items").get(0).get("status").asText())
                .isEqualTo("PENDING");
        assertThat(root.get("recordCounts").get("service_connection_status_change_requests").asLong())
                .isEqualTo(1);
        assertThat(root.get("alerts").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("alerts").get("items").get(0).get("title").asText()).isEqualTo("Export bundle alert");
        assertThat(root.get("recordCounts").get("tariff_plans").asLong()).isEqualTo(1);
        assertThat(root.get("invoiceItems").get("totalCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(root.get("invoiceItems").get("items").get(0).get("itemType").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("invoice_items").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(root.get("meterReadings").get("totalCount").asInt()).isEqualTo(3);
        assertThat(root.get("meterReadings").get("items"))
                .anySatisfy(
                        item -> assertThat(item.get("messageId").asText()).startsWith("exp-read"));
        assertThat(root.get("recordCounts").get("meter_readings").asLong()).isEqualTo(3);
        assertThat(root.get("tariffRules").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("tariffRules").get("items").get(0).get("calculationType").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("tariff_rules").asLong()).isEqualTo(1);
        assertThat(root.get("deviceInstallations").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("deviceInstallations").get("items").get(0).get("deviceId").asText())
                .isEqualTo(deviceId.toString());
        assertThat(root.get("paymentAllocations").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("paymentAllocations").get("items").get(0).get("invoiceId").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("device_installations").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("payment_allocations").asLong()).isEqualTo(1);
        assertThat(root.get("financialLedgerEntries").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("financialLedgerEntries").get("items").get(0).get("entryType").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("financial_ledger_entries").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("serviceConnectionStatusHistory").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("serviceConnectionStatusHistory").get("items").get(0).get("toStatus").asText())
                .isEqualTo("ACTIVE");
        assertThat(root.get("recordCounts").get("service_connection_status_history").asLong())
                .isGreaterThanOrEqualTo(1);
        assertThat(root.get("invoiceAdjustments").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("invoiceAdjustments").get("items").get(0).get("adjustmentType").asText())
                .isEqualTo("CREDIT");
        assertThat(root.get("recordCounts").get("invoice_adjustments").asLong()).isEqualTo(1);
        assertThat(root.get("customerUserLinks").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("customerUserLinks").get("items").get(0).get("customerId").asText())
                .isEqualTo(customerId.toString());
        assertThat(root.get("recordCounts").get("customer_user_links").asLong()).isEqualTo(1);
        assertThat(root.get("paymentRefunds").get("totalCount").asInt()).isEqualTo(1);
        assertThat(new java.math.BigDecimal(root.get("paymentRefunds").get("items").get(0).get("amount").asText()))
                .isEqualByComparingTo("1.00");
        assertThat(root.get("recordCounts").get("payment_refunds").asLong()).isEqualTo(1);
        assertThat(root.get("paymentRefundAllocations").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("paymentRefundAllocations").get("items").get(0).get("invoiceId").asText())
                .isNotBlank();
        assertThat(root.get("recordCounts").get("payment_refund_allocations").asLong()).isEqualTo(1);
        assertThat(root.get("paymentStatementBatches").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("paymentStatementBatches").get("items").get(0).get("statementReference").asText())
                .isEqualTo("STMT-EXP-1");
        assertThat(root.get("paymentStatementLines").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("paymentStatementLines").get("items").get(0).get("providerReference").asText())
                .isEqualTo("RCPT-EXP-1");
        assertThat(root.get("paymentReconciliations").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("payment_statement_batches").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("payment_statement_lines").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("payment_reconciliations").asLong()).isEqualTo(1);
        assertThat(root.get("supportTicketLinks").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("supportTicketLinks").get("items").get(0).get("linkType").asText()).isEqualTo("INVOICE");
        assertThat(root.get("recordCounts").get("support_ticket_links").asLong()).isEqualTo(1);
        assertThat(root.get("workOrderStatusHistory").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("workOrderStatusHistory").get("items").get(0).get("toStatus").asText())
                .isEqualTo("ASSIGNED");
        assertThat(root.get("recordCounts").get("work_order_status_history").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("workOrderFieldEvidence").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("workOrderFieldEvidence").get("items").get(0).get("inspectionNotes").asText())
                .isEqualTo("Export bundle field evidence");
        assertThat(root.get("workOrderEvidencePhotos").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("workOrderEvidencePhotos").get("items").get(0).get("caption").asText())
                .isEqualTo("Export photo");
        assertThat(root.get("workOrderPartsUsed").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("workOrderPartsUsed").get("items").get(0).get("notes").asText())
                .isEqualTo("Export part used");
        assertThat(root.get("recordCounts").get("work_order_field_evidence").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("work_order_evidence_photos").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("work_order_parts_used").asLong()).isEqualTo(1);
        assertThat(root.get("alertHistory").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("alertHistory").get("items").get(0).get("action").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("alert_history").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("preventiveMaintenanceSchedules").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("preventiveMaintenanceSchedules").get("items").get(0).get("title").asText())
                .isEqualTo("Export preventive schedule");
        assertThat(root.get("recordCounts").get("preventive_maintenance_schedules").asLong()).isEqualTo(1);
        assertThat(root.get("meterReadingCorrections").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("meterReadingCorrections").get("items").get(0).get("reason").asText())
                .isEqualTo("Export bundle correction");
        assertThat(new java.math.BigDecimal(
                        root.get("meterReadingCorrections").get("items").get(0).get("correctedValue").asText()))
                .isEqualByComparingTo("5.25");
        assertThat(root.get("recordCounts").get("meter_reading_corrections").asLong()).isEqualTo(1);
        assertThat(root.get("geographicAssetLocationHistory").get("totalCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(root.get("geographicAssetLocationHistory").get("items").get(0).get("changeKind").asText())
                .isNotBlank();
        assertThat(root.get("recordCounts").get("geographic_asset_location_history").asLong())
                .isGreaterThanOrEqualTo(2);
        assertThat(root.get("stockCountSessions").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("stockCountSessions").get("items").get(0).get("status").asText()).isEqualTo("OPEN");
        assertThat(root.get("stockCountLines").get("totalCount").asInt()).isEqualTo(1);
        assertThat(new java.math.BigDecimal(
                        root.get("stockCountLines").get("items").get(0).get("countedQuantity").asText()))
                .isEqualByComparingTo("9");
        assertThat(root.get("recordCounts").get("stock_count_sessions").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("stock_count_lines").asLong()).isEqualTo(1);
        assertThat(root.get("supportTicketStatusHistory").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("supportTicketStatusHistory").get("items").get(0).get("toStatus").asText())
                .isNotBlank();
        assertThat(root.get("recordCounts").get("support_ticket_status_history").asLong())
                .isGreaterThanOrEqualTo(1);
        assertThat(root.get("geographicAssets").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("geographicAssets").get("items"))
                .anySatisfy(item -> {
                    assertThat(item.get("name").asText()).isEqualTo("Export GIS asset");
                    assertThat(item.get("geometryType").asText()).isEqualTo("POINT");
                })
                .anySatisfy(item -> assertThat(item.get("linkedDeviceId").asText())
                        .isEqualTo(deviceId.toString()))
                .anySatisfy(item -> assertThat(item.get("linkedWorkOrderId").asText())
                        .isEqualTo(workOrderId.toString()))
                .anySatisfy(item -> assertThat(item.get("linkedServiceConnectionId").asText())
                        .isEqualTo(connectionId.toString()));
        assertThat(root.get("recordCounts").get("geographic_assets").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("stockMovements").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("stockMovements").get("items"))
                .anySatisfy(item -> {
                    assertThat(item.get("movementType").asText()).isEqualTo("RECEIPT");
                    assertThat(item.get("referenceNumber").asText()).isEqualTo("EXP-RECEIPT-1");
                });
        assertThat(root.get("recordCounts").get("stock_movements").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("inventoryItems").get("totalCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(root.get("inventoryItems").get("items"))
                .anySatisfy(item -> assertThat(item.get("itemCode").asText()).isEqualTo("EXP-ITEM-1"));
        assertThat(root.get("stockLocations").get("totalCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(root.get("stockLocations").get("items"))
                .anySatisfy(item -> assertThat(item.get("code").asText()).isEqualTo("EXP-WH"));
        assertThat(root.get("stockBalances").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("stockBalances").get("items"))
                .anySatisfy(item -> assertThat(new java.math.BigDecimal(item.get("quantityOnHand").asText()))
                        .isEqualByComparingTo("5"));
        assertThat(root.get("recordCounts").get("inventory_items").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("recordCounts").get("stock_locations").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("recordCounts").get("stock_balances").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("inventorySerialUnits").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("inventorySerialUnits").get("items").get(0).get("serialNumber").asText())
                .isEqualTo("EXP-SN-1");
        assertThat(root.get("inventorySerialUnits").get("items").get(0).get("status").asText()).isEqualTo("IN_STOCK");
        assertThat(root.get("recordCounts").get("inventory_serial_units").asLong()).isEqualTo(1);
        assertThat(root.get("serviceBoundaries").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("serviceBoundaries").get("items").get(0).get("name").asText())
                .isEqualTo("Export service boundary");
        assertThat(root.get("serviceBoundaries").get("items").get(0).get("boundaryGeojson").get("type").asText())
                .isEqualTo("Polygon");
        assertThat(root.get("recordCounts").get("service_boundaries").asLong()).isEqualTo(1);
        assertThat(root.get("storedFiles").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("storedFiles").get("items").get(0).get("originalFilename").asText())
                .isEqualTo("export-evidence.jpg");
        assertThat(root.get("storedFiles").get("items").get(0).get("contentSha256").asText()).isNotBlank();
        assertThat(root.get("recordCounts").get("stored_files").asLong()).isEqualTo(1);
        assertThat(root.get("telemetryIngestionFailures").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("telemetryIngestionFailures").get("items").get(0).get("failureCode").asText())
                .isEqualTo("NEGATIVE_READING");
        assertThat(root.get("telemetryIngestionFailures").get("items").get(0).get("messageId").asText())
                .isEqualTo("exp-fail-1");
        assertThat(root.get("recordCounts").get("telemetry_ingestion_failures").asLong()).isEqualTo(1);
        assertThat(root.get("manualMeterReadingSubmissions").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("manualMeterReadingSubmissions").get("items").get(0).get("approvalStatus").asText())
                .isEqualTo("APPROVED");
        assertThat(root.get("manualMeterReadingSubmissions").get("items").get(0).get("evidenceNotes").asText())
                .isEqualTo("Export bundle manual reading");
        assertThat(root.get("recordCounts").get("manual_meter_reading_submissions").asLong()).isEqualTo(1);
        assertThat(root.get("platformTenantLifecycleRequests").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("platformTenantLifecycleRequests").get("items").get(0).get("action").asText())
                .isEqualTo("SUSPEND");
        assertThat(root.get("platformTenantLifecycleRequests").get("items").get(0).get("status").asText())
                .isEqualTo("PENDING");
        assertThat(root.get("recordCounts").get("platform_tenant_lifecycle_requests").asLong()).isEqualTo(1);
        assertThat(root.get("tenantAuditLogs").get("totalCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(root.get("tenantAuditLogs").get("items"))
                .anySatisfy(item ->
                        assertThat(item.get("action").asText()).isEqualTo("TENANT_LIFECYCLE_CHANGE_REQUESTED"));
        assertThat(root.get("recordCounts").get("audit_logs").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    void tenantAdminCannotExportViaPlatformEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/platform/tenants/{id}/export", tenantId))
                .andExpect(status().isForbidden());
    }
}