package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Métricas, importação e exportação CSV (spec guests.md §1, §4 e §5). */
@SpringBootTest
@AutoConfigureMockMvc
class GuestIOMetricsIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "io-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        String token = objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new Person(id, token);
    }

    private UUID newEvent(Person person) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Casamento\"}"))
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private UUID newGuest(Person person, UUID eventId, String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("guests-io-metrics.AC-01")
    @Tag("guests-io-metrics.AV-01")
    @DisplayName("métricas contam confirmados, recusados, pendentes e lugares")
    void metrics() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID ana = newGuest(person, eventId, "Ana");
        UUID bia = newGuest(person, eventId, "Bia");
        UUID carla = newGuest(person, eventId, "Carla");
        newGuest(person, eventId, "Duda");
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, true, 2)", ana);
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, true, 0)", bia);
        jdbc.update("INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, false, 1)", carla);

        MvcResult result = mvc.perform(get("/api/v1/events/" + eventId + "/guests/metrics")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("total").asInt()).isEqualTo(4);
        assertThat(body.get("confirmed").asInt()).isEqualTo(2);
        assertThat(body.get("declined").asInt()).isEqualTo(1);
        assertThat(body.get("pending").asInt()).isEqualTo(1);
        assertThat(body.get("totalSeats").asInt()).isEqualTo(4);
    }

    @Test
    @Tag("guests-io-metrics.AC-02")
    @Tag("guests-io-metrics.AV-02")
    @DisplayName("importação CSV grava linhas válidas e devolve as inválidas em errors")
    void importCsv() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Amigos\"}"))
                .andReturn();
        String csv = """
                name,email,phone,group,companions_allowed,dietary_restrictions
                Ana,ana@example.com,11999999999,Amigos,2,sem cebola
                Bia,bia@example.com,,Amigos,1,
                ,invalid@example.com,,,0,
                Bia,invalid-email,,,0,
                Carla,carla@example.com,,,11,
                Daniel,daniel@example.com,,Grupo Inexistente,0,
                """;
        MockMultipartFile file =
                new MockMultipartFile("file", "guests.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        MvcResult result = mvc.perform(multipart("/api/v1/events/" + eventId + "/guests/import")
                        .file(file)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("imported").asInt()).isEqualTo(2);
        assertThat(body.get("skipped").asInt()).isEqualTo(4);
        assertThat(body.get("errors").size()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guests WHERE event_id = ?", Integer.class, eventId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "SELECT invite_status FROM guests WHERE event_id = ? AND name = 'Ana'", String.class, eventId))
                .isEqualTo("PENDING");
    }

    @Test
    @Tag("guests-io-metrics.AC-03")
    @Tag("guests-io-metrics.AV-03")
    @DisplayName("exportação CSV traz cabeçalho, convidados e grupo por nome")
    void exportCsv() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        MvcResult group = mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Família Noiva\"}"))
                .andReturn();
        UUID groupId = UUID.fromString(json(group).get("id").asText());
        mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"groupId\":\"" + groupId + "\"}"))
                .andReturn();

        MvcResult result = mvc.perform(get("/api/v1/events/" + eventId + "/guests/export")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentType()).contains("text/csv");
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("name,email,phone,group,companions_allowed,dietary_restrictions");
        assertThat(body).contains("Ana");
        assertThat(body).contains("Família Noiva");
    }

    @Test
    @Tag("guests-io-metrics.AC-05")
    @Tag("guests-io-metrics.AV-05")
    @DisplayName("sem token responde 401; não membro responde 404 nas três rotas")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);

        for (String path : new String[] {"/metrics", "/export"}) {
            assertThat(mvc.perform(get("/api/v1/events/" + eventId + "/guests" + path))
                            .andReturn()
                            .getResponse()
                            .getStatus())
                    .isEqualTo(401);
            MvcResult denied = mvc.perform(get("/api/v1/events/" + eventId + "/guests" + path)
                            .header("Authorization", "Bearer " + other.token()))
                    .andReturn();
            assertThat(denied.getResponse().getStatus()).isEqualTo(404);
            assertThat(json(denied).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        }

        MockMultipartFile file =
                new MockMultipartFile("file", "guests.csv", "text/csv", "name\nAna\n".getBytes(StandardCharsets.UTF_8));
        MvcResult anonymousImport = mvc.perform(multipart("/api/v1/events/" + eventId + "/guests/import")
                        .file(file))
                .andReturn();
        assertThat(anonymousImport.getResponse().getStatus()).isEqualTo(401);
    }
}
