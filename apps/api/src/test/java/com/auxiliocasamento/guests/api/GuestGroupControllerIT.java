package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contrato HTTP dos grupos de convidados (spec {@code guests.md} §4 e §5). */
@SpringBootTest
@AutoConfigureMockMvc
class GuestGroupControllerIT {

    private static final String PASSWORD = "senha-secreta-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "group-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"" + PASSWORD + "\"}"))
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
        return UUID.fromString(json(result).get("id").asText());
    }

    private MvcResult createGroup(Person person, UUID eventId, String name) throws Exception {
        return mvc.perform(post("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("guests-core.AC-06")
    @Tag("guests-core.AV-09")
    @DisplayName("criar, listar, renomear e excluir grupo desvincula os convidados")
    void groupLifecycle() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        MvcResult created = createGroup(person, eventId, "Família Noiva");
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        UUID groupId = UUID.fromString(json(created).get("id").asText());

        MvcResult list = mvc.perform(get("/api/v1/events/" + eventId + "/guest-groups")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(list.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(list).size()).isEqualTo(1);

        MvcResult renamed = mvc.perform(patch("/api/v1/events/" + eventId + "/guest-groups/" + groupId)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Família da Noiva\"}"))
                .andReturn();
        assertThat(renamed.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(renamed).get("name").asText()).isEqualTo("Família da Noiva");

        MvcResult guest = mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"groupId\":\"" + groupId + "\"}"))
                .andReturn();
        UUID guestId = UUID.fromString(json(guest).get("id").asText());

        MvcResult removed = mvc.perform(delete("/api/v1/events/" + eventId + "/guest-groups/" + groupId)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(removed.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guest_groups WHERE id = ?", Integer.class, groupId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT group_id FROM guests WHERE id = ?", UUID.class, guestId))
                .isNull();
    }

    @Test
    @Tag("guests-core.AC-06")
    @Tag("guests-core.AV-10")
    @DisplayName("grupo inexistente ou de outro evento responde 404 NOT_FOUND sem alterar nada")
    void groupNotFound() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID groupId = UUID.fromString(
                json(createGroup(owner, eventId, "Amigos")).get("id").asText());

        MvcResult renameOther = mvc.perform(patch("/api/v1/events/" + newEvent(other) + "/guest-groups/" + groupId)
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Invadido\"}"))
                .andReturn();
        MvcResult deleteUnknown = mvc.perform(delete("/api/v1/events/" + eventId + "/guest-groups/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();

        assertThat(renameOther.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(renameOther).get("error").get("code").asText()).isEqualTo("NOT_FOUND");
        assertThat(deleteUnknown.getResponse().getStatus()).isEqualTo(404);
        assertThat(jdbc.queryForObject("SELECT name FROM guest_groups WHERE id = ?", String.class, groupId))
                .isEqualTo("Amigos");
    }
}
