package com.aquasense.translation;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.aquasense.translation.api.TranslationLookupApi;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TranslationFoundationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private AuthorizationService authorizationService;

    @Autowired
    private TranslationLookupApi translationLookupApi;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantA;
    private UUID tenantB;
    private UUID adminA;
    private UUID memberA;

    @BeforeEach
    void setUp() {
        tenantA = tenantManagementService
                .create("Translation A", "TEN-TR-A-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("Translation B", "TEN-TR-B-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        adminA = userIdentityService
                .findOrCreate("tr-admin-a", "tr-admin-a@example.com", "Translation Admin A")
                .getId();
        memberA = userIdentityService
                .findOrCreate("tr-member-a", "tr-member-a@example.com", "Translation Member A")
                .getId();
        tenantMembershipService.grantMembership(tenantA, adminA, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantA, memberA, AuthorizationService.ROLE_TENANT_MEMBER);
        var adminB = userIdentityService.findOrCreate("tr-admin-b", "tr-admin-b@example.com", "Translation Admin B");
        tenantMembershipService.grantMembership(tenantB, adminB.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void newTenantAdminReceivesTranslationManageAndEnglishDefault() {
        assertThat(authorizationService.userHasPermission(adminA, tenantA, "translation.manage")).isTrue();
        assertThat(authorizationService.userHasPermission(memberA, tenantA, "translation.manage")).isFalse();

        bindTenant(tenantA);
        Integer english = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM tenant_languages WHERE tenant_id = ? AND code = 'en' AND is_default AND enabled",
                Integer.class,
                tenantA);
        assertThat(english).isEqualTo(1);
    }

    @Test
    void lookupPrefersTenantThenPlatformThenEnglish() {
        enableLanguage(tenantA, "am", "Amharic");
        insertTenantTranslation(tenantA, "am", "inventory.title", "የተከራይ ክምችት");

        TenantContext.setTenantId(tenantA);
        try {
            assertThat(translationLookupApi.lookup(tenantA, "am", "inventory.title"))
                    .contains("የተከራይ ክምችት");
            assertThat(translationLookupApi.lookup(tenantA, "am", "public.signIn.title")).contains("ግባ");
            assertThat(translationLookupApi.lookup(tenantA, "am", "common.save")).contains("Save");
        } finally {
            TenantContext.clear();
        }
        TenantContext.setTenantId(tenantB);
        try {
            assertThat(translationLookupApi.lookup(tenantB, "am", "inventory.title")).contains("ክምችት");
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void publishedCatalogIsVersionedCachedAndTenantScoped() throws Exception {
        enableLanguage(tenantA, "am", "Amharic");
        insertTenantTranslation(tenantA, "am", "inventory.title", "የተከራይ ክምችት");

        MvcResult first = mockMvc.perform(get("/api/v1/translations")
                        .param("language", "am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "tr-member-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andExpect(header().exists("ETag"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=30")))
                .andExpect(jsonPath("$.translations['inventory.title']").value("የተከራይ ክምችት"))
                .andExpect(jsonPath("$.translations['common.save']").value("Save"))
                .andReturn();

        String etag = first.getResponse().getHeader("ETag");
        mockMvc.perform(get("/api/v1/translations")
                        .param("language", "am")
                        .header("If-None-Match", etag)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantA, "tr-member-a"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isNotModified());

        mockMvc.perform(get("/api/v1/translations")
                        .param("language", "am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantB, "tr-admin-b"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicEndpointReturnsOnlyPublicTextWithoutAuthentication() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/public/translations").param("language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations['public.signIn.title']").value("Sign in"))
                .andExpect(jsonPath("$.translations['inventory.title']").doesNotExist())
                .andReturn();

        JsonNode translations = objectMapper.readTree(result.getResponse().getContentAsString()).get("translations");
        translations.fieldNames().forEachRemaining(key -> assertThat(key).startsWith("public."));
    }

    @Test
    void authenticatedCatalogRequiresTenantMembership() throws Exception {
        mockMvc.perform(get("/api/v1/translations")
                        .param("language", "en")
                        .header("X-Tenant-ID", tenantA.toString()))
                .andExpect(status().isForbidden());
    }

    private void enableLanguage(UUID tenantId, String code, String name) {
        bindTenant(tenantId);
        jdbcTemplate.update(
                """
                INSERT INTO tenant_languages (tenant_id, code, name, enabled, is_default)
                VALUES (?, ?, ?, TRUE, FALSE)
                ON CONFLICT (tenant_id, code) DO UPDATE SET enabled = TRUE
                """,
                tenantId,
                code,
                name);
        jdbcTemplate.update(
                """
                INSERT INTO tenant_translation_versions (tenant_id, language_code, version)
                VALUES (?, ?, 1)
                ON CONFLICT (tenant_id, language_code) DO UPDATE SET version = tenant_translation_versions.version + 1
                """,
                tenantId,
                code);
    }

    private void insertTenantTranslation(UUID tenantId, String language, String key, String value) {
        bindTenant(tenantId);
        jdbcTemplate.update(
                """
                INSERT INTO translations (tenant_id, language_code, translation_key, value, status)
                VALUES (?, ?, ?, ?, 'PUBLISHED')
                ON CONFLICT (tenant_id, language_code, translation_key)
                DO UPDATE SET value = EXCLUDED.value, status = 'PUBLISHED', updated_at = NOW()
                """,
                tenantId,
                language,
                key,
                value);
        jdbcTemplate.update(
                """
                UPDATE tenant_translation_versions
                SET version = version + 1, updated_at = NOW()
                WHERE tenant_id = ? AND language_code = ?
                """,
                tenantId,
                language);
    }

    private void bindTenant(UUID tenantId) {
        jdbcTemplate.queryForObject("SELECT set_config('app.tenant_id', ?, false)", String.class, tenantId.toString());
    }
}
