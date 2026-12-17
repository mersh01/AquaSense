package com.aquasense.platform.api;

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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    private ObjectMapper objectMapper;

    private UUID tenantId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Export Utility",
                        "TEN-EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();

        mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/customers")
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
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/devices")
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
        assertThat(root.get("customers").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("customers").get("items").get(0).get("customerNumber").asText())
                .isEqualTo("CUS-EXP");
        assertThat(root.get("organizationLevels")).hasSizeGreaterThan(0);
        assertThat(root.get("devices").get("totalCount").asInt()).isEqualTo(1);
        assertThat(root.get("devices").get("items").get(0).get("serialNumber").asText()).isEqualTo("SN-EXP-1");
        assertThat(root.get("recordCounts").get("devices").asLong()).isEqualTo(1);
        assertThat(root.get("recordCounts").get("invoices").asLong()).isZero();
    }

    @Test
    @WithMockUser(roles = "TENANT_ADMIN")
    void tenantAdminCannotExportViaPlatformEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/platform/tenants/{id}/export", tenantId))
                .andExpect(status().isForbidden());
    }
}