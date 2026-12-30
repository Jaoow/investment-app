package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private EmailVerificationChallengeRepository challengeRepository;

    @Test
    void registersAndLogsInWithoutBearerThenLoadsCurrentUser() throws Exception {
        String email = "auth-" + UUID.randomUUID() + "@example.com";

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.emailVerification").value("UNVERIFIED"));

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
        void rejectsNewRegistrationPasswordsExceedingBcryptByteLimit() throws Exception {
                mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                                                .content(objectMapper.writeValueAsString(
                                                                new Credentials("Investidor", "long-" + UUID.randomUUID() + "@example.com", "é".repeat(37)))))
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
        void externalProvidersAreDisabledWithoutARealIdentityAdapter() throws Exception {
                mockMvc.perform(get("/auth/providers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].provider").value("GOOGLE"))
                                .andExpect(jsonPath("$[0].available").value(false))
                                .andExpect(jsonPath("$[1].provider").value("APPLE"))
                                .andExpect(jsonPath("$[1].available").value(false))
                                .andExpect(jsonPath("$[2].provider").value("MICROSOFT"))
                                .andExpect(jsonPath("$[2].available").value(false));
                        mockMvc.perform(post("/auth/external/GOOGLE/login").contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"code\":\"test-code\",\"state\":\"test-state\"}"))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.code").value("EXTERNAL_PROVIDER_UNAVAILABLE"));
        }

    @Test
    void updatesOnlyTheAuthenticatedUsersProfile() throws Exception {
        String first = registerAndLogin();
        String second = registerAndLogin();

        mockMvc.perform(put("/auth/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nome atualizado\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/auth/me").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/auth/me").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nome atualizado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nome atualizado"));
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Nome atualizado"));
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Investidor"));
    }

        @Test
        void verificationRequestFailsClosedWithoutDeliveryAndDoesNotPersistAChallenge() throws Exception {
                String access = registerAndLogin();
                long before = challengeRepository.count();
                mockMvc.perform(post("/auth/email-verification/request").header("Authorization", "Bearer " + access))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(jsonPath("$.code").value("VERIFICATION_UNAVAILABLE"));
                assertEquals(before, challengeRepository.count());
        }

    @Test
    void changingPasswordRequiresCurrentPasswordAndRevokesOnlyThatAccountsSessions() throws Exception {
        String email = "password-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk());
        JsonNode first = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode second = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String other = registerAndLogin();
        String body = "{\"currentPassword\":\"password123\",\"newPassword\":\"new-password123\"}";

        mockMvc.perform(put("/auth/password").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/auth/password").header("Authorization", "Bearer " + first.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-password123\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/auth/password").header("Authorization", "Bearer " + first.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("currentPassword", "password123", "newPassword", "é".repeat(37)))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/auth/password").header("Authorization", "Bearer " + first.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
        for (JsonNode session : new JsonNode[]{first, second}) {
            mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + session.get("token").asText()))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("refreshToken", session.get("refreshToken").asText()))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + other)).andExpect(status().isOk());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "new-password123"))))
                .andExpect(status().isOk());
    }

    @Test
    void managesOnlySessionsOwnedByTheAuthenticatedUser() throws Exception {
        String first = registerAndLogin();
        String other = registerAndLogin();
        mockMvc.perform(get("/auth/sessions")).andExpect(status().isUnauthorized());
        JsonNode sessions = objectMapper.readTree(mockMvc.perform(get("/auth/sessions")
                        .header("Authorization", "Bearer " + first))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].current").value(true))
                .andExpect(jsonPath("$[0].refreshTokenHash").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        String sessionId = sessions.get(0).get("id").asText();
        String confirmation = "{\"password\":\"password123\"}";
        mockMvc.perform(delete("/auth/sessions/" + sessionId).header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + first)).andExpect(status().isOk());
        mockMvc.perform(delete("/auth/sessions/" + sessionId).header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/auth/sessions/" + sessionId).header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content(confirmation))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + first)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + other)).andExpect(status().isOk());
    }

    @Test
    void deletingAccountRequiresPasswordAndDeletesOnlyItsOwnPortfolio() throws Exception {
        String email = "delete-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials("Investidor", email, "password123"))))
                .andExpect(status().isOk());
        JsonNode tokens = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Credentials(null, email, "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String first = tokens.get("token").asText();
        String other = registerAndLogin();
        JsonNode portfolio = objectMapper.readTree(mockMvc.perform(post("/v1/portfolio")
                        .header("Authorization", "Bearer " + first).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Minha carteira\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long portfolioId = portfolio.get("id").asLong();
        long userId = objectMapper.readTree(mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + first))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        jdbcTemplate.update("insert into portfolio (name, user_id, market_code, parent_portfolio_id, position_revision) values (?, ?, ?, ?, 0)",
                "Exterior", userId, "US", portfolioId);
        long childId = jdbcTemplate.queryForObject("select id from portfolio where parent_portfolio_id = ?", Long.class, portfolioId);
        jdbcTemplate.update("insert into b3_import_history (portfolio_id, user_id, file_name, file_hash, imported_at, status) values (?, ?, ?, ?, CURRENT_TIMESTAMP, ?)",
                portfolioId, userId, "import.xlsx", "test-hash", "SUCCESS");
        jdbcTemplate.update("insert into portfolio_share (portfolio_id, token_hash, include_values, expires_at, created_at) values (?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                portfolioId, UUID.randomUUID().toString());
        mockMvc.perform(delete("/auth/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/auth/me").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v1/portfolio/" + portfolio.get("id").asLong())
                        .header("Authorization", "Bearer " + first)).andExpect(status().isOk());
        mockMvc.perform(delete("/auth/me").header("Authorization", "Bearer " + first)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"password123\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + first)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", tokens.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + other)).andExpect(status().isOk());
        mockMvc.perform(get("/v1/portfolio/" + portfolio.get("id").asLong())
                        .header("Authorization", "Bearer " + other)).andExpect(status().isNotFound());
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from portfolio where id in (?, ?)", Integer.class, portfolioId, childId));
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from b3_import_history where user_id = ?", Integer.class, userId));
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from portfolio_share where portfolio_id = ?", Integer.class, portfolioId));
        assertEquals(0, jdbcTemplate.queryForObject("select count(*) from auth_session where user_id = ?", Integer.class, userId));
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
