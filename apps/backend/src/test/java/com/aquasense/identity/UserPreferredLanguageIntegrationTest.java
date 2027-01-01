package com.aquasense.identity;

import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserPreferredLanguageIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserIdentityService userIdentityService;

    @Test
    @WithMockUser(username = "lang-user")
    void savesPreferredLanguageOnProfile() throws Exception {
        userIdentityService.findOrCreate("lang-user", "lang-user@example.com", "Language User");

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(patch("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredLanguage\":\"am\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("am"));

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("am"));
    }

    @Test
    @WithMockUser(username = "lang-user-invalid")
    void rejectsUnknownPreferredLanguage() throws Exception {
        userIdentityService.findOrCreate("lang-user-invalid", "lang-user-invalid@example.com", "Language User");

        mockMvc.perform(patch("/api/v1/users/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredLanguage\":\"zz\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicLanguagesAreAvailableWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/public/languages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("am"))
                .andExpect(jsonPath("$[1].code").value("en"));
    }
}
