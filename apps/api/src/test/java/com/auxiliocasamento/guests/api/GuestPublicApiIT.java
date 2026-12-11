package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.auxiliocasamento.guests.GuestPublicApi;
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

/** API pública de métricas do guests para o dashboard do events (spec guests.md §6). */
@SpringBootTest
@AutoConfigureMockMvc
class GuestPublicApiIT {

    @Autowired
    private GuestPublicApi guestPublicApi;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Tag("guests-io-metrics.AC-04")
    @Tag("guests-io-metrics.AV-04")
    @DisplayName("getMetrics devolve os mesmos números do endpoint de métricas")
    void getMetrics() throws Exception {
        String email = "public-metrics-" + UUID.randomUUID() + "@example.com";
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
        MvcResult created = mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/events")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\"}"))
                .andReturn();
        UUID eventId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id")
                .asText());
        UUID guestId = jdbc.queryForObject(
                "INSERT INTO guests (event_id, name) VALUES (?, 'Ana') RETURNING id", UUID.class, eventId);
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, true, 3)", guestId);

        var data = guestPublicApi.getMetrics(eventId);
        MvcResult endpoint = mvc.perform(
                        get("/api/v1/events/" + eventId + "/guests/metrics").header("Authorization", "Bearer " + token))
                .andReturn();
        var body = objectMapper.readTree(endpoint.getResponse().getContentAsString(StandardCharsets.UTF_8));

        assertThat(data.total()).isEqualTo(1).isEqualTo(body.get("total").asInt());
        assertThat(data.confirmed())
                .isEqualTo(1)
                .isEqualTo(body.get("confirmed").asInt());
        assertThat(data.declined()).isZero().isEqualTo(body.get("declined").asInt());
        assertThat(data.pending()).isZero().isEqualTo(body.get("pending").asInt());
        assertThat(data.totalSeats())
                .isEqualTo(4)
                .isEqualTo(body.get("totalSeats").asInt());
    }
}
