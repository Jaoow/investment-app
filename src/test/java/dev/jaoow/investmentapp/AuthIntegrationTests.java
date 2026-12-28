package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registersAndLogsInWithoutBearerThenLoadsCurrentUser() throws Exception {
        String email = "auth-" + UUID.randomUUID() + "@example.com";

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode loginResponse = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginResponse.get("token").asText();
        String refreshToken = loginResponse.get("refreshToken").asText();

        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        MvcResult refreshResult = mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();
        JsonNode refreshed = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        assertNotEquals(refreshToken, refreshed.get("refreshToken").asText());

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + refreshed.get("token").asText()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshAndAccessTokensForThatSession() throws Exception {
        String email = "logout-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk());

        MvcResult login = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode tokens = objectMapper.readTree(login.getResponse().getContentAsString());

        mockMvc.perform(post("/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", tokens.get("refreshToken").asText()))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + tokens.get("token").asText()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", tokens.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsRegistrationWithShortPassword() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new Credentials("Investidor", "short-" + UUID.randomUUID() + "@example.com", "1234567"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void rejectsRefreshWithoutToken() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void onboardingIsAccountScopedPersistentAndReopenable() throws Exception {
        String first = registerAndLogin();
        String second = registerAndLogin();
        mockMvc.perform(get("/auth/onboarding")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/onboarding").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dismissed").value(false))
                .andExpect(jsonPath("$.investments").value(false));
        mockMvc.perform(put("/auth/onboarding/steps/INVESTMENTS").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investments").value(true));
        mockMvc.perform(put("/auth/onboarding/steps/GOALS").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investments").value(true))
                .andExpect(jsonPath("$.goals").value(true));
        mockMvc.perform(put("/auth/onboarding/visibility").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dismissed\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dismissed").value(true));
        mockMvc.perform(put("/auth/onboarding/visibility").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dismissed\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dismissed").value(false))
                .andExpect(jsonPath("$.investments").value(true));
        mockMvc.perform(get("/auth/onboarding").header("Authorization", "Bearer " + second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.investments").value(false))
                .andExpect(jsonPath("$.goals").value(false));
        mockMvc.perform(put("/auth/onboarding/visibility").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/auth/onboarding/steps/UNKNOWN").header("Authorization", "Bearer " + first))
                .andExpect(status().isBadRequest());
    }

    @Test
    void simultaneousOnboardingUpdatesPreserveBothSteps() throws Exception {
        String token = registerAndLogin();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return mockMvc.perform(put("/auth/onboarding/steps/INVESTMENTS")
                        .header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
            });
            var second = executor.submit(() -> {
                start.await();
                return mockMvc.perform(put("/auth/onboarding/steps/GOALS")
                        .header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
            });
            start.countDown();
            org.junit.jupiter.api.Assertions.assertEquals(200, first.get(10, TimeUnit.SECONDS));
            org.junit.jupiter.api.Assertions.assertEquals(200, second.get(10, TimeUnit.SECONDS));
        }
        mockMvc.perform(get("/auth/onboarding").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investments").value(true))
                .andExpect(jsonPath("$.goals").value(true));
    }

    private String registerAndLogin() throws Exception {
        String email = "onboarding-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk());
        MvcResult login = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void forbidsRoleAssignmentForRegularUsers() throws Exception {
        String email = "role-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk());
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(post("/auth/assign-role")
                        .header("Authorization", "Bearer " + token)
                        .param("email", email)
                        .param("role", "ROLE_ADMIN"))
                .andExpect(status().isForbidden());
    }

    private record Credentials(String name, String email, String password) {
    }
}
