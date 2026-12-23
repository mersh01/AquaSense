package com.aquasense.platform;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StoredFileUploadIntegrationTest extends PostgresIntegrationTest {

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

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("File Tenant", "TEN-FIL-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("file-admin", "file@example.com", "File Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void acceptsMultipartUploadWithinConfiguredSizeLimit() throws Exception {
        byte[] jpeg = new byte[2 * 1024 * 1024];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        jpeg[2] = (byte) 0xff;
        jpeg[3] = (byte) 0xdb;
        MockMultipartFile file = new MockMultipartFile("file", "large.jpg", "image/jpeg", jpeg);

        mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void uploadsImageAndReturnsStorageUri() throws Exception {
        byte[] jpeg = new byte[16];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        jpeg[2] = (byte) 0xff;
        jpeg[3] = (byte) 0xdb;
        MockMultipartFile file = new MockMultipartFile("file", "evidence.jpg", "image/jpeg", jpeg);

        MvcResult upload = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(upload.getResponse().getContentAsString());
        assertThat(body.get("storageUri").asText()).startsWith("aquasense-file://");
        UUID fileId = UUID.fromString(body.get("id").asText());

        mockMvc.perform(get("/api/v1/files/{id}/download", fileId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());
    }
}