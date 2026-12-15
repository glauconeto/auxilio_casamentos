package com.auxiliocasamento.events.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auxiliocasamento.auth.application.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Aceite de convite com o access token ainda válido de uma conta que não existe mais (spec
 * events.md §4): 401 {@code INVALID_TOKEN}, em vez da violação de chave estrangeira que virava 500.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InviteAcceptUnknownAccountIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("input-error-responses.AC-09")
    @Tag("input-error-responses.AV-13")
    @DisplayName("aceite com token de conta inexistente → 401 INVALID_TOKEN; membros e convite intactos")
    void acceptWithTheTokenOfAnAccountThatDoesNotExist() throws Exception {
        String email = "invite-" + UUID.randomUUID() + "@example.com";
        String owner = json(mvc.perform(post("/api/v1/auth/register")
                                .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email
                                        + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                        .andReturn())
                .get("accessToken")
                .asText();
        UUID eventId = UUID.fromString(json(mvc.perform(post("/api/v1/events")
                                .header("Authorization", "Bearer " + owner)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\"}"))
                        .andReturn())
                .get("id")
                .asText());
        String invite = json(mvc.perform(post("/api/v1/events/" + eventId + "/invites")
                                .header("Authorization", "Bearer " + owner))
                        .andReturn())
                .get("token")
                .asText();
        String unknownAccount = jwtService.generateAccessToken(UUID.randomUUID());

        mvc.perform(post("/api/v1/invites/" + invite + "/accept").header("Authorization", "Bearer " + unknownAccount))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM event_members WHERE event_id = ?", Integer.class, eventId))
                .isEqualTo(1);
        mvc.perform(get("/api/v1/invites/" + invite).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
    }
}
