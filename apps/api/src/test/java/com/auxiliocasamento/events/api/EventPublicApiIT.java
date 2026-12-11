package com.auxiliocasamento.events.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.events.EventPublicApi;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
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

/** API pública do events consumida por guests (spec events.md §9; dívida events-public-api). */
@SpringBootTest
@AutoConfigureMockMvc
class EventPublicApiIT {

    @Autowired
    private EventPublicApi eventPublicApi;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Tag("guests-core.AC-08")
    @Tag("guests-core.AV-12")
    @DisplayName("isMember e getWeddingDate refletem membros e data do evento")
    void publicApi() throws Exception {
        String email = "public-api-" + UUID.randomUUID() + "@example.com";
        MvcResult registered = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        String token = objectMapper
                .readTree(registered.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("accessToken")
                .asText();
        UUID userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        UUID stranger = UUID.randomUUID();
        LocalDate weddingDate = LocalDate.of(2027, 6, 14);

        MvcResult created = mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/events")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\",\"weddingDate\":\"" + weddingDate + "\"}"))
                .andReturn();
        UUID eventId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id")
                .asText());

        assertThat(eventPublicApi.isMember(eventId, userId)).isTrue();
        assertThat(eventPublicApi.isMember(eventId, stranger)).isFalse();
        assertThat(eventPublicApi.getWeddingDate(eventId)).contains(weddingDate);
        assertThat(eventPublicApi.getWeddingDate(UUID.randomUUID())).isEmpty();
    }
}
