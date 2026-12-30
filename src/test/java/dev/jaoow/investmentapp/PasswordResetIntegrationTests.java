package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jaoow.investmentapp.application.service.user.PasswordResetEmailSender;
import dev.jaoow.investmentapp.domain.entity.user.EmailVerification;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import dev.jaoow.investmentapp.domain.repository.user.PasswordResetChallengeRepository;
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
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetIntegrationTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
        @Autowired private PasswordResetChallengeRepository challenges;
    @MockBean private PasswordResetEmailSender sender;

    @Test
    void resetUsesSingleUseTokenAndRevokesExistingSessions() throws Exception {
        String email = "reset-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Investidor", "email", email, "password", "password123"))))
                .andExpect(status().isOk());
        var user = userRepository.findByEmail(email).orElseThrow();
        user.setEmailVerification(EmailVerification.LEGACY_ASSUMED);
        userRepository.saveAndFlush(user);
        JsonNode tokens = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        when(sender.isAvailable()).thenReturn(true);
        mockMvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "unknown@example.com"))))
                .andExpect(status().isNoContent());
        ArgumentCaptor<String> challenge = ArgumentCaptor.forClass(String.class);
        verify(sender).send(eq(email), challenge.capture());
        String body = objectMapper.writeValueAsString(Map.of("token", challenge.getValue(), "newPassword", "new-password123"));
        mockMvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + tokens.get("token").asText()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", tokens.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "new-password123"))))
                .andExpect(status().isOk());
    }

    @Test
    void resetDoesNotSendForUnverifiedAccountsAndRejectsExpiredTokens() throws Exception {
        String email = "reset-expired-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Investidor", "email", email, "password", "password123"))))
                .andExpect(status().isOk());
        when(sender.isAvailable()).thenReturn(true);
        String request = objectMapper.writeValueAsString(Map.of("email", email));
        mockMvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNoContent());
        verify(sender, never()).send(anyString(), anyString());
        var user = userRepository.findByEmail(email).orElseThrow();
        user.setEmailVerification(EmailVerification.VERIFIED);
        userRepository.saveAndFlush(user);
        mockMvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNoContent());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(sender).send(eq(email), token.capture());
        var challenge = challenges.findAll().stream().filter(item -> item.getUser().getId().equals(user.getId()))
                .findFirst().orElseThrow();
        challenge.setExpiresAt(Instant.EPOCH);
        challenges.saveAndFlush(challenge);
        mockMvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", token.getValue(), "newPassword", "new-password123"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isOk());
    }
}