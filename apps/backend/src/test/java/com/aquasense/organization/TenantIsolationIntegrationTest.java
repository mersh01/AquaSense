package com.aquasense.organization;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.aquasense.support.PostgresIntegrationTest;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantIsolationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        tenantA = tenantManagementService
                .create("Tenant A", "TEN-A-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("Tenant B", "TEN-B-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
    }

    @Test
    void tenantAMemberCannotAccessTenantBOrganizationData() throws Exception {
        mockMvc.perform(get("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformOperatorCannotAccessTenantOrganizationEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/organization-levels")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("platform")
                                .roles("PLATFORM_OPERATOR"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void organizationDataStaysWithinTenantBoundary() throws Exception {
        UUID levelA = createRootLevel(tenantA, "Region", "REGION");
        createRootLevel(tenantB, "District", "DISTRICT");

        mockMvc.perform(get("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk());

        MvcResult tenantAList = mockMvc.perform(get("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode levels = objectMapper.readTree(tenantAList.getResponse().getContentAsString());
        assertThat(levels).hasSize(1);
        assertThat(levels.get(0).get("id").asText()).isEqualTo(levelA.toString());

        mockMvc.perform(get("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantB))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isOk());

        MvcResult tenantBList = mockMvc.perform(get("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantB))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode levelsB = objectMapper.readTree(tenantBList.getResponse().getContentAsString());
        assertThat(levelsB).hasSize(1);
        assertThat(levelsB.get(0).get("code").asText()).isEqualTo("DISTRICT");
    }

    private UUID createRootLevel(UUID tenantId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": 1
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("id")
                .asText());
    }
}