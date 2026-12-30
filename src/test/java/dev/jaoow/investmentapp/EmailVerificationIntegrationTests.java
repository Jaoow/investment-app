package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jaoow.investmentapp.application.service.user.VerificationEmailSender;
import dev.jaoow.investmentapp.domain.entity.user.EmailVerificationChallenge;
import dev.jaoow.investmentapp.domain.repository.user.EmailVerificationChallengeRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EmailVerificationIntegrationTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
        @Autowired private EmailVerificationChallengeRepository challengeRepository;
    @MockBean private VerificationEmailSender emailSender;

    @Test
    void verificationRequiresSingleUseTokenAndDoesNotAffectOtherAccounts() throws Exception {
        String email = "verify-" + UUID.randomUUID() + "@example.com";
        String otherEmail = "verify-other-" + UUID.randomUUID() + "@example.com";
        String token = registerAndLogin(email);
        String otherToken = registerAndLogin(otherEmail);

        mockMvc.perform(post("/auth/email-verification/request"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/email-verification/request").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        ArgumentCaptor<String> challenge = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq(email), challenge.capture());
        EmailVerificationChallenge stored = challengeRepository.findAll().stream()
                .filter(item -> item.getEmail().equals(email)).findFirst().orElseThrow();
        assertNotEquals(challenge.getValue(), stored.getTokenHash());
        String body = objectMapper.writeValueAsString(Map.of("token", challenge.getValue()));
        mockMvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emailVerification").value("VERIFIED"));
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emailVerification").value("UNVERIFIED"));
    }

    @Test
    void expiredVerificationTokenCannotVerifyAnAccount() throws Exception {
        String email = "expired-" + UUID.randomUUID() + "@example.com";
        String accessToken = registerAndLogin(email);
        mockMvc.perform(post("/auth/email-verification/request").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNoContent());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq(email), token.capture());
        EmailVerificationChallenge stored = challengeRepository.findAll().stream()
                .filter(item -> item.getEmail().equals(email)).findFirst().orElseThrow();
        stored.setExpiresAt(Instant.EPOCH);
        challengeRepository.saveAndFlush(stored);
        mockMvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", token.getValue()))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emailVerification").value("UNVERIFIED"));
    }

    @Test
    void emailChangeRequiresPasswordAndVerificationBeforeChangingLogin() throws Exception {
        String oldEmail = "old-" + UUID.randomUUID() + "@example.com";
        String newEmail = "new-" + UUID.randomUUID() + "@example.com";
        String accessToken = registerAndLogin(oldEmail);
        String wrong = objectMapper.writeValueAsString(Map.of("password", "wrong", "newEmail", newEmail));
        mockMvc.perform(put("/auth/email").header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isUnauthorized());
        String request = objectMapper.writeValueAsString(Map.of("password", "password123", "newEmail", newEmail));
        mockMvc.perform(put("/auth/email").header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(oldEmail));
        ArgumentCaptor<String> challenge = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq(newEmail), challenge.capture());
        mockMvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", challenge.getValue()))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + accessToken)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", newEmail, "password", "password123"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", oldEmail, "password", "password123"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void emailChangeCannotClaimAnExistingAccount() throws Exception {
        String oldEmail = "owner-" + UUID.randomUUID() + "@example.com";
        String takenEmail = "taken-" + UUID.randomUUID() + "@example.com";
        String access = registerAndLogin(oldEmail);
        String other = registerAndLogin(takenEmail);
        mockMvc.perform(put("/auth/email").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "password123", "newEmail", takenEmail))))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(oldEmail));
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(takenEmail));
    }

    private String registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Investidor", "email", email, "password", "password123"))))
                .andExpect(status().isOk());
        String body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(body);
        return response.get("token").asText();
    }
}