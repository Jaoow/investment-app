package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jaoow.investmentapp.application.service.user.ExternalIdentity;
import dev.jaoow.investmentapp.application.service.user.ExternalIdentityGateway;
import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ExternalIdentityIntegrationTests {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private ExternalIdentityGateway gateway;

    @Test
    void linksOnlyAfterReauthenticationAndNeverAutomaticallyByEmail() throws Exception {
        String email = "external-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Investidor", "email", email, "password", "password123"))))
                .andExpect(status().isOk());
        JsonNode passwordLogin = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String access = passwordLogin.get("token").asText();
        when(gateway.availableProviders()).thenReturn(Set.of(ExternalProvider.GOOGLE));
        when(gateway.verify(ExternalProvider.GOOGLE, "test-code", "test-state"))
                .thenReturn(new ExternalIdentity(ExternalProvider.GOOGLE, "https://issuer.example", "external-subject", email, true));
        String externalProof = objectMapper.writeValueAsString(Map.of("code", "test-code", "state", "test-state"));
        mockMvc.perform(post("/auth/external/GOOGLE/login").contentType(MediaType.APPLICATION_JSON).content(externalProof))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/external/GOOGLE/link").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "test-code", "state", "test-state", "password", "wrong"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/external/GOOGLE/link").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "test-code", "state", "test-state", "password", "password123"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/external").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].provider").value("GOOGLE"));
        String otherEmail = "other-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Investidor", "email", otherEmail, "password", "password123"))))
                .andExpect(status().isOk());
        String otherAccess = objectMapper.readTree(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", otherEmail, "password", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mockMvc.perform(post("/auth/external/GOOGLE/link").header("Authorization", "Bearer " + otherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "test-code", "state", "test-state", "password", "password123"))))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/auth/external").header("Authorization", "Bearer " + otherAccess))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        JsonNode externalLogin = objectMapper.readTree(mockMvc.perform(post("/auth/external/GOOGLE/login")
                        .contentType(MediaType.APPLICATION_JSON).content(externalProof))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(delete("/auth/external/GOOGLE").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"password123\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + externalLogin.get("token").asText()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/external/GOOGLE/login").contentType(MediaType.APPLICATION_JSON).content(externalProof))
                .andExpect(status().isUnauthorized());
    }
}