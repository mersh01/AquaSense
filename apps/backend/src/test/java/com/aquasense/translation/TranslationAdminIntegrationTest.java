package com.aquasense.translation;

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

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TranslationAdminIntegrationTest extends PostgresIntegrationTest {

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

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        tenantA = tenantManagementService
                .create("Translate Admin A", "TEN-TA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("Translate Admin B", "TEN-TB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var adminA = userIdentityService.findOrCreate("ta-admin-a", "ta-admin-a@example.com", "Admin A");
        var memberA = userIdentityService.findOrCreate("ta-member-a", "ta-member-a@example.com", "Member A");
        var adminB = userIdentityService.findOrCreate("ta-admin-b", "ta-admin-b@example.com", "Admin B");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantA, memberA.getId(), AuthorizationService.ROLE_TENANT_MEMBER);
        tenantMembershipService.grantMembership(tenantB, adminB.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void adminCanAddDisableSearchEditImportExportAndPublish() throws Exception {
        mockMvc.perform(post("/api/v1/translations/admin/languages")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"am","name":"Amharic"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("am"))
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(get("/api/v1/translations/admin/entries")
                        .param("language", "am")
                        .param("q", "inventory")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].key").value("inventory.title"));

        mockMvc.perform(put("/api/v1/translations/admin/entries")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"am","key":"inventory.title","value":"የተከራይ ክምችት"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.tenantValue").value("የተከራይ ክምችት"));

        mockMvc.perform(get("/api/v1/translations")
                        .param("language", "am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations['inventory.title']").value("ክምችት"));

        mockMvc.perform(post("/api/v1/translations/admin/publish")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"am"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(1));

        mockMvc.perform(get("/api/v1/translations")
                        .param("language", "am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations['inventory.title']").value("የተከራይ ክምችት"));

        MvcResult csv = mockMvc.perform(get("/api/v1/translations/admin/export")
                        .param("language", "am")
                        .param("format", "csv")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andReturn();
        String csvBody = csv.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csvBody).contains("inventory.title");
        assertThat(csvBody).contains("የተከራይ ክምችት");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "am.json",
                "application/json",
                """
                {"common.save":"አስቀምጥ"}
                """.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/translations/admin/import")
                        .file(file)
                        .param("language", "am")
                        .param("format", "json")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importedCount").value(1));

        mockMvc.perform(patch("/api/v1/translations/admin/languages/am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(get("/api/v1/translations/admin/languages")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantB, "ta-admin-b"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='am')]").isEmpty());
    }

    @Test
    void rejectsUnknownKeysHtmlPlaceholdersAndUnauthorizedUsers() throws Exception {
        mockMvc.perform(post("/api/v1/translations/admin/languages")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"am"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/translations/admin/entries")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"am","key":"unknown.key","value":"Nope"}
                                """)
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/translations/admin/entries")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"am","key":"common.save","value":"<b>Save</b>"}
                                """)
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/translations/admin/entries")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"en","key":"public.signIn.welcome","value":"Welcome"}
                                """)
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/translations/admin/languages")
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/translations/admin/languages")
                        .header("X-Tenant-ID", tenantA.toString())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                                "ta-member-a")))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/translations/admin/languages/en")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false}
                                """)
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void completionPercentUsesPublishedCoverage() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/translations/admin/languages")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "ta-admin-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode languages = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(languages.get(0).get("code").asText()).isEqualTo("en");
        assertThat(languages.get(0).get("completionPercent").asInt()).isEqualTo(100);
    }
}
