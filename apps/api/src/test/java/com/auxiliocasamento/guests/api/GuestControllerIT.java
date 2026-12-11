package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Contrato HTTP do núcleo de convidados (spec guests.md §3, §4; api.md §3, §4). */
@SpringBootTest
@AutoConfigureMockMvc
class GuestControllerIT {

    private static final String PASSWORD = "senha-secreta-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "guest-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana Silva\",\"password\":\"" + PASSWORD
                                + "\"}"))
                .andExpect(status().isCreated())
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
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private MvcResult postGuest(Person person, UUID eventId, String body) throws Exception {
        return mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult listGuests(Person person, UUID eventId, String query) throws Exception {
        return mvc.perform(get("/api/v1/events/" + eventId + "/guests" + query)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private UUID addRsvp(UUID guestId, boolean attending) {
        jdbc.update(
                "INSERT INTO guest_rsvps (guest_id, attending, companions_count) VALUES (?, ?, 1)", guestId, attending);
        return guestId;
    }

    @Test
    @Tag("guests-core.AC-02")
    @Tag("guests-core.AV-02")
    @DisplayName("membro cadastra convidado: 201 com PENDING, sem RSVP e com grupo")
    void createGuest() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        MvcResult group = mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Família Noiva\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = json(group).get("id").asText();

        MvcResult result = postGuest(
                person,
                eventId,
                "{\"name\":\" Ana Silva \",\"email\":\"ana@example.com\",\"phone\":\"11999999999\",\"groupId\":\""
                        + groupId + "\",\"companionsAllowed\":2}");

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = json(result);
        assertThat(body.get("name").asText()).isEqualTo("Ana Silva");
        assertThat(body.get("inviteStatus").asText()).isEqualTo("PENDING");
        assertThat(body.get("rsvp").isNull()).isTrue();
        assertThat(body.get("group").get("name").asText()).isEqualTo("Família Noiva");
        assertThat(body.get("companionsAllowed").asInt()).isEqualTo(2);
    }

    @Test
    @Tag("guests-core.AC-02")
    @Tag("guests-core.AV-03")
    @DisplayName("nome em branco e e-mail inválido respondem 422 sem gravar")
    void invalidCreate() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);

        MvcResult blank = postGuest(person, eventId, "{\"name\":\"   \"}");
        MvcResult badEmail = postGuest(person, eventId, "{\"name\":\"Ana\",\"email\":\"não-email\"}");

        assertThat(blank.getResponse().getStatus()).isEqualTo(422);
        assertThat(json(blank).get("error").get("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(badEmail.getResponse().getStatus()).isEqualTo(422);
        assertThat(json(badEmail).get("error").get("details").isArray()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guests WHERE event_id = ?", Integer.class, eventId))
                .isZero();
    }

    @Test
    @Tag("guests-core.AC-03")
    @Tag("guests-core.AV-04")
    @DisplayName("listagem paginada e ordenada, com meta de seis campos")
    void listPagingAndSort() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        postGuest(person, eventId, "{\"name\":\"Bia\"}");
        postGuest(person, eventId, "{\"name\":\"Ana\"}");
        postGuest(person, eventId, "{\"name\":\"Carla\"}");

        MvcResult result = listGuests(person, eventId, "?page=0&size=2&sort=name,desc");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("data").size()).isEqualTo(2);
        assertThat(body.get("data").get(0).get("name").asText()).isEqualTo("Carla");
        assertThat(body.get("data").get(1).get("name").asText()).isEqualTo("Bia");
        JsonNode meta = body.get("meta");
        assertThat(meta.get("page").asInt()).isZero();
        assertThat(meta.get("size").asInt()).isEqualTo(2);
        assertThat(meta.get("total").asInt()).isEqualTo(3);
        assertThat(meta.get("totalPages").asInt()).isEqualTo(2);
        assertThat(meta.get("hasNext").asBoolean()).isTrue();
        assertThat(meta.get("hasPrevious").asBoolean()).isFalse();
    }

    @Test
    @Tag("guests-core.AC-03")
    @Tag("guests-core.AV-05")
    @DisplayName("parâmetros de paginação inválidos não recebem valor padrão silencioso")
    void invalidPaging() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);

        MvcResult tooBig = listGuests(person, eventId, "?size=101");
        MvcResult negative = listGuests(person, eventId, "?page=-1");
        MvcResult badSort = listGuests(person, eventId, "?sort=email,asc");

        assertThat(tooBig.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(tooBig).get("error").get("code").asText()).isEqualTo("MAX_PAGE_SIZE_EXCEEDED");
        assertThat(negative.getResponse().getStatus()).isEqualTo(400);
        assertThat(badSort.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(badSort).get("error").get("code").asText()).isEqualTo("MALFORMED_REQUEST");
    }

    @Test
    @Tag("guests-core.AC-03")
    @Tag("guests-core.AV-06")
    @DisplayName("filtros de grupo, status, presença e busca combinam-se")
    void filters() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        MvcResult group = mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Amigos\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = json(group).get("id").asText();
        UUID ana = UUID.fromString(json(postGuest(
                        person,
                        eventId,
                        "{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"groupId\":\"" + groupId + "\"}"))
                .get("id")
                .asText());
        postGuest(person, eventId, "{\"name\":\"Bia\",\"email\":\"bia@example.com\"}");
        addRsvp(ana, true);

        MvcResult result =
                listGuests(person, eventId, "?groupId=" + groupId + "&inviteStatus=PENDING&attending=true&search=ANA");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(result).get("data");
        assertThat(data.size()).isEqualTo(1);
        assertThat(data.get(0).get("name").asText()).isEqualTo("Ana");
        assertThat(data.get(0).get("rsvp").get("attending").asBoolean()).isTrue();
    }

    @Test
    @Tag("guests-core.AC-04")
    @Tag("guests-core.AV-07")
    @DisplayName("PATCH atualiza notes, preserva e-mail nulo e rejeita name em branco sem alterar")
    void updateGuest() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID guestId =
                UUID.fromString(json(postGuest(person, eventId, "{\"name\":\"Ana\",\"email\":\"ana@example.com\"}"))
                        .get("id")
                        .asText());

        MvcResult ok = mvc.perform(patch("/api/v1/guests/" + guestId)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"nova nota\",\"email\":null,\"companionsAllowed\":3}"))
                .andReturn();
        MvcResult bad = mvc.perform(patch("/api/v1/guests/" + guestId)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andReturn();

        assertThat(ok.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(ok);
        assertThat(body.get("notes").asText()).isEqualTo("nova nota");
        assertThat(body.get("email").asText()).isEqualTo("ana@example.com");
        assertThat(body.get("companionsAllowed").asInt()).isEqualTo(3);
        assertThat(bad.getResponse().getStatus()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT name FROM guests WHERE id = ?", String.class, guestId))
                .isEqualTo("Ana");
    }

    @Test
    @Tag("guests-core.AC-05")
    @Tag("guests-core.AV-08")
    @DisplayName("excluir convidado apaga o RSVP; convidado de outro evento responde 404")
    void deleteGuest() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID guestId = UUID.fromString(
                json(postGuest(owner, eventId, "{\"name\":\"Ana\"}")).get("id").asText());
        addRsvp(guestId, true);

        MvcResult otherEventDelete = mvc.perform(
                        delete("/api/v1/guests/" + guestId).header("Authorization", "Bearer " + other.token()))
                .andReturn();
        MvcResult deleted = mvc.perform(
                        delete("/api/v1/guests/" + guestId).header("Authorization", "Bearer " + owner.token()))
                .andReturn();

        assertThat(otherEventDelete.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(otherEventDelete).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guests WHERE id = ?", Integer.class, guestId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guest_rsvps WHERE guest_id = ?", Integer.class, guestId))
                .isZero();
    }

    @Test
    @Tag("guests-core.AC-07")
    @Tag("guests-core.AV-11")
    @DisplayName("sem token responde 401; não membro responde 404 EVENT_NOT_FOUND")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID guestId = UUID.fromString(
                json(postGuest(owner, eventId, "{\"name\":\"Ana\"}")).get("id").asText());

        MvcResult anonymous =
                mvc.perform(get("/api/v1/events/" + eventId + "/guests")).andReturn();
        MvcResult nonMember = listGuests(other, eventId, "");
        MvcResult nonMemberPatch = mvc.perform(patch("/api/v1/guests/" + guestId)
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Invadido\"}"))
                .andReturn();

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(nonMember.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(nonMember).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        assertThat(nonMemberPatch.getResponse().getStatus()).isEqualTo(404);
    }
}
