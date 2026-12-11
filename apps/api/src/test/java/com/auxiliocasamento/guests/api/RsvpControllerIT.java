package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contrato HTTP do convite e do RSVP público (spec guests.md §4, §5; api.md §8). */
@SpringBootTest
@AutoConfigureMockMvc
class RsvpControllerIT {

    @DynamicPropertySource
    static void rateLimitWindow(DynamicPropertyRegistry registry) {
        // Janela longa: a virada de 60s no meio do teste de 6 requisições daria falso verde.
        registry.add("app.security.rate-limits.rsvp.window-seconds", () -> 3600);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "rsvp-" + UUID.randomUUID() + "@example.com";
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

    private UUID newGuest(Person person, UUID eventId, int companionsAllowed) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"companionsAllowed\":" + companionsAllowed + "}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private MvcResult invite(Person person, UUID guestId) throws Exception {
        return mvc.perform(post("/api/v1/guests/" + guestId + "/invite")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
    }

    private MvcResult submit(String token, String ip, String body) throws Exception {
        return mvc.perform(post("/api/v1/rsvp/" + token)
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("guests-rsvp.AC-01")
    @Tag("guests-rsvp.AC-02")
    @Tag("guests-rsvp.AV-01")
    @Tag("guests-rsvp.AV-03")
    @DisplayName("membro gera convite; convidado abre a prévia pública e o status vira VIEWED")
    void inviteAndPreview() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person, LocalDate.of(2027, 6, 14));
        UUID guestId = newGuest(person, eventId, 2);

        MvcResult issued = invite(person, guestId);
        assertThat(issued.getResponse().getStatus()).isEqualTo(200);
        String token = json(issued).get("token").asText();
        assertThat(token).matches("[0-9a-f]{64}");
        assertThat(jdbc.queryForObject("SELECT invite_status FROM guests WHERE id = ?", String.class, guestId))
                .isEqualTo("SENT");

        MvcResult preview = mvc.perform(get("/api/v1/rsvp/" + token)).andReturn();
        assertThat(preview.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(preview);
        assertThat(body.get("guestName").asText()).isEqualTo("Ana");
        assertThat(body.get("companionsAllowed").asInt()).isEqualTo(2);
        assertThat(body.get("weddingDate").asText()).isEqualTo("2027-06-14");
        assertThat(jdbc.queryForObject("SELECT invite_status FROM guests WHERE id = ?", String.class, guestId))
                .isEqualTo("VIEWED");
    }

    @Test
    @Tag("guests-rsvp.AC-01")
    @Tag("guests-rsvp.AV-02")
    @DisplayName("não membro não consegue gerar convite de convidado alheio")
    void nonMemberInvite() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID guestId = newGuest(owner, newEvent(owner, null), 0);
        jdbc.update("UPDATE guests SET rsvp_token = NULL WHERE id = ?", guestId);

        MvcResult result = invite(other, guestId);

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(result).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        assertThat(jdbc.queryForObject("SELECT rsvp_token FROM guests WHERE id = ?", String.class, guestId))
                .isNull();
    }

    @Test
    @Tag("guests-rsvp.AC-02")
    @Tag("guests-rsvp.AV-04")
    @DisplayName("token desconhecido ou vencido responde 401 em GET e POST")
    void invalidToken() throws Exception {
        Person person = newPerson();
        UUID guestId = newGuest(person, newEvent(person, null), 1);
        String token = json(invite(person, guestId)).get("token").asText();
        jdbc.update("UPDATE guests SET rsvp_token_expires_at = now() - interval '1 day' WHERE id = ?", guestId);
        String ip = "ip-" + UUID.randomUUID();

        MvcResult unknownGet =
                mvc.perform(get("/api/v1/rsvp/" + UUID.randomUUID())).andReturn();
        MvcResult expiredGet = mvc.perform(get("/api/v1/rsvp/" + token)).andReturn();
        MvcResult unknownPost = submit(UUID.randomUUID().toString(), ip, "{\"attending\":true,\"companionsCount\":0}");
        MvcResult expiredPost = submit(token, ip, "{\"attending\":true,\"companionsCount\":0}");

        for (MvcResult result : new MvcResult[] {unknownGet, expiredGet, unknownPost, expiredPost}) {
            assertThat(result.getResponse().getStatus()).isEqualTo(401);
            assertThat(json(result).get("error").get("code").asText()).isEqualTo("INVALID_RSVP_TOKEN");
        }
    }

    @Test
    @Tag("guests-rsvp.AC-03")
    @Tag("guests-rsvp.AV-05")
    @DisplayName("duas submissões atualizam a mesma resposta e o status vira RESPONDED")
    void submitUpsert() throws Exception {
        Person person = newPerson();
        UUID guestId = newGuest(person, newEvent(person, null), 2);
        String token = json(invite(person, guestId)).get("token").asText();
        String ip = "ip-" + UUID.randomUUID();

        MvcResult first = submit(token, ip, "{\"attending\":true,\"companionsCount\":1,\"notes\":\"primeira\"}");
        MvcResult second = submit(token, ip, "{\"attending\":false,\"companionsCount\":0,\"notes\":\"segunda\"}");

        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        assertThat(second.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(second).get("attending").asBoolean()).isFalse();
        assertThat(json(second).get("companionsCount").asInt()).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guest_rsvps WHERE guest_id = ?", Integer.class, guestId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT notes FROM guest_rsvps WHERE guest_id = ?", String.class, guestId))
                .isEqualTo("segunda");
        assertThat(jdbc.queryForObject("SELECT invite_status FROM guests WHERE id = ?", String.class, guestId))
                .isEqualTo("RESPONDED");
    }

    @Test
    @Tag("guests-rsvp.AC-04")
    @Tag("guests-rsvp.AV-06")
    @DisplayName("acompanhantes excedidos, attending nulo e JSON malformado não gravam")
    void validation() throws Exception {
        Person person = newPerson();
        UUID guestId = newGuest(person, newEvent(person, null), 2);
        String token = json(invite(person, guestId)).get("token").asText();
        String ip = "ip-" + UUID.randomUUID();

        MvcResult exceeded = submit(token, ip, "{\"attending\":true,\"companionsCount\":3}");
        MvcResult nullAttending = submit(token, ip, "{\"attending\":null,\"companionsCount\":0}");
        MvcResult malformed = submit(token, ip, "{");

        assertThat(exceeded.getResponse().getStatus()).isEqualTo(422);
        assertThat(json(exceeded).get("error").get("code").asText()).isEqualTo("COMPANIONS_EXCEEDED");
        assertThat(nullAttending.getResponse().getStatus()).isEqualTo(422);
        assertThat(json(nullAttending).get("error").get("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(malformed.getResponse().getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM guest_rsvps WHERE guest_id = ?", Integer.class, guestId))
                .isZero();
    }

    @Test
    @Tag("guests-rsvp.AC-05")
    @Tag("guests-rsvp.AV-07")
    @DisplayName("sexta submissão no mesmo IP responde 429 com Retry-After")
    void rateLimit() throws Exception {
        Person person = newPerson();
        UUID guestId = newGuest(person, newEvent(person, null), 1);
        String token = json(invite(person, guestId)).get("token").asText();
        String ip = "ratelimit-" + UUID.randomUUID();
        String body = "{\"attending\":true,\"companionsCount\":0}";

        for (int i = 0; i < 5; i++) {
            assertThat(submit(token, ip, body).getResponse().getStatus()).isEqualTo(200);
        }
        MvcResult blocked = submit(token, ip, body);

        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(json(blocked).get("error").get("code").asText()).isEqualTo("RATE_LIMITED");
        assertThat(blocked.getResponse().getHeader("Retry-After")).isNotNull();
    }
}
