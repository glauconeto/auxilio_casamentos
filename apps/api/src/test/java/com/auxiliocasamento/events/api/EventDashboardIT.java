package com.auxiliocasamento.events.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contrato HTTP do dashboard e verificação da porta de convidados (events.md §3 e §4). */
@SpringBootTest
@AutoConfigureMockMvc
class EventDashboardIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @SpyBean
    private GuestMetricsQuery guestMetricsQuery;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "dashboard-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        String token = json(result).get("accessToken").asText();
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new Person(id, token);
    }

    private UUID newEvent(Person person, LocalDate weddingDate) throws Exception {
        String date = weddingDate == null ? "" : ",\"weddingDate\":\"" + weddingDate + "\"";
        MvcResult result = mvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Casamento\"" + date + "}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private UUID newGuest(Person person, UUID eventId) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\"}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private MvcResult dashboard(String token, UUID eventId) throws Exception {
        return mvc.perform(get("/api/v1/events/" + eventId + "/dashboard").header("Authorization", "Bearer " + token))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("events-dashboard.AC-01")
    @Tag("events-dashboard.AC-04")
    @Tag("events-dashboard.AV-01")
    @Tag("events-dashboard.AV-05")
    @DisplayName("membro consulta dashboard com convidados reais e budget/tarefas neutros")
    void dashboardWithGuests() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person, LocalDate.of(2027, 6, 14));
        UUID guestId = newGuest(person, eventId);
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, true, 2)", guestId);

        MvcResult result = dashboard(person.token(), eventId);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("eventId").asText()).isEqualTo(eventId.toString());
        assertThat(body.get("daysUntilWedding").isNull()).isFalse();
        assertThat(body.get("guests").get("total").asInt()).isEqualTo(1);
        assertThat(body.get("guests").get("confirmed").asInt()).isEqualTo(1);
        assertThat(body.get("guests").get("pending").asInt()).isZero();
        assertThat(body.get("budget").get("percentUsed").asInt()).isZero();
        assertThat(body.get("budget").get("planned").asText()).isEqualTo("0");
        assertThat(body.get("upcomingTasks").size()).isZero();
        assertThat(body.get("alerts").size()).isZero();
    }

    @Test
    @Tag("events-dashboard.AC-01")
    @Tag("events-dashboard.AV-02")
    @DisplayName("sem token responde 401; não membro responde 404 EVENT_NOT_FOUND")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner, null);

        MvcResult anonymous = dashboard(null, eventId);
        MvcResult denied = dashboard(other.token(), eventId);

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(denied).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
    }

    @Test
    @Tag("events-dashboard.AC-02")
    @Tag("events-dashboard.AV-03")
    @DisplayName("evento sem data devolve daysUntilWedding nulo")
    void withoutWeddingDate() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person, null);

        JsonNode body = json(dashboard(person.token(), eventId));

        assertThat(body.get("weddingDate").isNull()).isTrue();
        assertThat(body.get("daysUntilWedding").isNull()).isTrue();
    }

    @Test
    @Tag("events-dashboard.AC-03")
    @Tag("events-dashboard.AC-06")
    @Tag("events-dashboard.AV-04")
    @Tag("events-dashboard.AV-07")
    @DisplayName("porta de convidados responde métricas e o cache evita o segundo cálculo")
    void portAndCache() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person, null);
        newGuest(person, eventId);

        var metrics = guestMetricsQuery.getMetrics(eventId);
        assertThat(metrics.pending()).isEqualTo(1);
        clearInvocations(guestMetricsQuery);

        assertThat(dashboard(person.token(), eventId).getResponse().getStatus()).isEqualTo(200);
        assertThat(dashboard(person.token(), eventId).getResponse().getStatus()).isEqualTo(200);

        verify(guestMetricsQuery, times(1)).getMetrics(eventId);
        String key = "dashboard:" + eventId;
        assertThat(redis.hasKey(key)).isTrue();
        Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(60);
    }
}
