package com.auxiliocasamento.events.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * Casal como membros do evento: convite por link, lista de membros, saída e
 * titularidade (spec {@code events.md} §4 a §6; ADR-010). Roda contra o
 * Docker Compose (Postgres + Redis + Flyway).
 */
@SpringBootTest
@AutoConfigureMockMvc
class EventMembersIT {

    private static final String PASSWORD = "senha-secreta-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String name, String token) {}

    // ---------------------------------------------------------------- helpers

    private Person newPerson(String name) throws Exception {
        String email = "mb-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"" + name + "\",\"password\":\"" + PASSWORD
                                + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String token = json(result).get("accessToken").asText();
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new Person(id, name, token);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private ResultActions as(
            Person p, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + p.token()));
    }

    private UUID createEvent(Person owner) throws Exception {
        MvcResult result = as(
                        owner,
                        post("/api/v1/events")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento de " + owner.name()
                                        + "\",\"weddingDate\":\"2027-06-14\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private ResultActions createInvite(Person p, UUID eventId) throws Exception {
        return as(p, post("/api/v1/events/" + eventId + "/invites"));
    }

    private String invite(Person p, UUID eventId) throws Exception {
        return json(createInvite(p, eventId).andExpect(status().isCreated()).andReturn())
                .get("token")
                .asText();
    }

    private ResultActions preview(Person p, String token) throws Exception {
        return as(p, get("/api/v1/invites/" + token));
    }

    private ResultActions accept(Person p, String token) throws Exception {
        return as(p, post("/api/v1/invites/" + token + "/accept"));
    }

    /** Ana cria o evento e Bia entra por convite. */
    private UUID coupleEvent(Person ana, Person bia) throws Exception {
        UUID eventId = createEvent(ana);
        accept(bia, invite(ana, eventId)).andExpect(status().isOk());
        return eventId;
    }

    private ResultActions leave(Person p, UUID eventId) throws Exception {
        return as(p, delete("/api/v1/events/" + eventId + "/members/me"));
    }

    private UUID ownerOf(UUID eventId) {
        return jdbc.queryForObject("SELECT owner_id FROM events WHERE id = ?", UUID.class, eventId);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private int members(UUID eventId) {
        return count("SELECT count(*) FROM event_members WHERE event_id = ?", eventId);
    }

    private int invites(UUID eventId) {
        return count("SELECT count(*) FROM event_invites WHERE event_id = ?", eventId);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    // ------------------------------------------------------------------ acesso ao evento

    @Test
    @Tag("events-members.AC-02")
    @Tag("events-members.AV-02")
    @DisplayName("quem entrou por convite recebe 200 no detalhe do evento")
    void invitedMemberReadsEvent() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        as(bia, get("/api/v1/events/" + eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()));
    }

    @Test
    @Tag("events-members.AC-03")
    @Tag("events-members.AV-03")
    @DisplayName("membro não titular altera o evento (200), mas não o apaga (403 NOT_EVENT_OWNER)")
    void nonOwnerUpdatesButCannotDelete() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        as(
                        bia,
                        patch("/api/v1/events/" + eventId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Novo título\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Novo título"));
        as(bia, delete("/api/v1/events/" + eventId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("NOT_EVENT_OWNER"));
        assertThat(count("SELECT count(*) FROM events WHERE id = ?", eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-03")
    @Tag("events-members.AV-04")
    @DisplayName("titular apaga o evento com outro membro: evento, membros e convite somem")
    void ownerDeletesEventWithPartner() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);
        jdbc.update(
                "INSERT INTO event_invites (event_id, token_hash, created_by, expires_at) VALUES (?, ?, ?, now() + interval '1 day')",
                eventId,
                sha256(UUID.randomUUID().toString()),
                ana.id());

        as(ana, delete("/api/v1/events/" + eventId)).andExpect(status().isNoContent());

        assertThat(count("SELECT count(*) FROM events WHERE id = ?", eventId)).isZero();
        assertThat(members(eventId)).isZero();
        assertThat(invites(eventId)).isZero();
    }

    @Test
    @Tag("events-members.AC-04")
    @Tag("events-members.AV-05")
    @DisplayName("GET /events de quem entrou por convite lista o evento do casal")
    void invitedMemberListsEvent() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        MvcResult result =
                as(bia, get("/api/v1/events")).andExpect(status().isOk()).andReturn();
        List<String> ids = new ArrayList<>();
        json(result).get("data").forEach(e -> ids.add(e.get("id").asText()));
        assertThat(ids).containsExactly(eventId.toString());
    }

    // ------------------------------------------------------------------ convite

    @Test
    @Tag("events-members.AC-05")
    @Tag("events-members.AV-06")
    @DisplayName("gerar convite → 201 com token base64url de 43 caracteres e prazo de 7 dias; banco guarda só o hash")
    void createInvite() throws Exception {
        Person ana = newPerson("Ana");
        UUID eventId = createEvent(ana);

        JsonNode body =
                json(createInvite(ana, eventId).andExpect(status().isCreated()).andReturn());
        String token = body.get("token").asText();
        Instant expiresAt = Instant.parse(body.get("expiresAt").asText());

        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        assertThat(expiresAt).isCloseTo(Instant.now().plus(Duration.ofDays(7)), within(1, ChronoUnit.MINUTES));
        String stored =
                jdbc.queryForObject("SELECT token_hash FROM event_invites WHERE event_id = ?", String.class, eventId);
        assertThat(stored).isEqualTo(sha256(token)).isNotEqualTo(token);
    }

    @Test
    @Tag("events-members.AC-05")
    @Tag("events-members.AC-09")
    @Tag("events-members.AV-07")
    @DisplayName("novo convite invalida o anterior: o primeiro token dá 404, o segundo 200")
    void newInviteReplacesPrevious() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String first = invite(ana, eventId);
        String second = invite(ana, eventId);

        preview(bia, first)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("INVITE_NOT_FOUND"));
        preview(bia, second).andExpect(status().isOk());
        assertThat(invites(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-06")
    @Tag("events-members.AV-08")
    @DisplayName("gerar convite com dois membros → 409 EVENT_FULL, sem convite no banco")
    void createInviteWhenFull() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        createInvite(ana, eventId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EVENT_FULL"));
        assertThat(invites(eventId)).isZero();
    }

    @Test
    @Tag("events-members.AC-07")
    @Tag("events-members.AC-09")
    @Tag("events-members.AV-09")
    @DisplayName("revogar convite invalida o token; revogar sem convite pendente também responde 204")
    void revokeInvite() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String token = invite(ana, eventId);

        as(ana, delete("/api/v1/events/" + eventId + "/invites")).andExpect(status().isNoContent());
        accept(bia, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("INVITE_NOT_FOUND"));
        as(ana, delete("/api/v1/events/" + eventId + "/invites")).andExpect(status().isNoContent());
        assertThat(members(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-08")
    @Tag("events-members.AV-10")
    @DisplayName("prévia mostra título, data, quem convidou e prazo, sem tornar a pessoa membro")
    void previewInvite() throws Exception {
        Person ana = newPerson("Ana Souza");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String token = invite(ana, eventId);

        JsonNode body = json(preview(bia, token).andExpect(status().isOk()).andReturn());

        List<String> fields = new ArrayList<>();
        body.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("eventTitle", "weddingDate", "invitedBy", "expiresAt");
        assertThat(body.get("eventTitle").asText()).isEqualTo("Casamento de Ana Souza");
        assertThat(body.get("weddingDate").asText()).isEqualTo("2027-06-14");
        assertThat(body.get("invitedBy").asText()).isEqualTo("Ana Souza");
        assertThat(members(eventId)).isEqualTo(1);
        assertThat(invites(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-09")
    @Tag("events-members.AV-11")
    @DisplayName("token inventado ou convite vencido → 404 INVITE_NOT_FOUND na prévia e no aceite")
    void unknownAndExpiredTokens() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String expired = invite(ana, eventId);
        jdbc.update("UPDATE event_invites SET expires_at = now() - interval '1 minute' WHERE event_id = ?", eventId);

        for (String token : List.of("token-inventado-" + UUID.randomUUID(), expired)) {
            preview(bia, token)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("INVITE_NOT_FOUND"));
            accept(bia, token)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("INVITE_NOT_FOUND"));
        }
        assertThat(members(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-10")
    @Tag("events-members.AC-09")
    @Tag("events-members.AV-12")
    @DisplayName("aceite → 200 com o evento; Bia vira OWNER não titular; o mesmo token depois dá 404")
    void acceptInvite() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String token = invite(ana, eventId);

        accept(bia, token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(eventId.toString()));

        assertThat(jdbc.queryForObject(
                        "SELECT role FROM event_members WHERE event_id = ? AND user_id = ?",
                        String.class,
                        eventId,
                        bia.id()))
                .isEqualTo("OWNER");
        assertThat(ownerOf(eventId)).isEqualTo(ana.id());
        assertThat(invites(eventId)).isZero();
        accept(bia, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("INVITE_NOT_FOUND"));
    }

    @Test
    @Tag("events-members.AC-11")
    @Tag("events-members.AV-13")
    @DisplayName("quem gerou não aceita o próprio convite (409 ALREADY_MEMBER); o convite segue valendo")
    void inviterCannotAcceptOwnInvite() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = createEvent(ana);
        String token = invite(ana, eventId);

        accept(ana, token)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ALREADY_MEMBER"));
        accept(bia, token).andExpect(status().isOk());
        assertThat(members(eventId)).isEqualTo(2);
    }

    @Test
    @Tag("events-members.AC-11")
    @Tag("events-members.AV-14")
    @DisplayName("aceite com o evento já completo (corrida simulada no banco) → 409 EVENT_FULL")
    void acceptWhenFull() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        Person carla = newPerson("Carla");
        UUID eventId = createEvent(ana);
        String token = invite(ana, eventId);
        jdbc.update("INSERT INTO event_members (event_id, user_id, role) VALUES (?, ?, 'OWNER')", eventId, bia.id());

        accept(carla, token)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EVENT_FULL"));
        assertThat(count("SELECT count(*) FROM event_members WHERE event_id = ? AND user_id = ?", eventId, carla.id()))
                .isZero();
    }

    // ------------------------------------------------------------------ membros e saída

    @Test
    @Tag("events-members.AC-12")
    @Tag("events-members.AV-15")
    @DisplayName("lista de membros em ordem de entrada, com titular marcado e sem e-mail")
    void listMembers() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        JsonNode body = json(as(bia, get("/api/v1/events/" + eventId + "/members"))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(body.isArray()).isTrue();
        assertThat(body).hasSize(2);
        JsonNode first = body.get(0);
        List<String> fields = new ArrayList<>();
        first.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("userId", "name", "avatarUrl", "owner", "joinedAt");
        assertThat(first.get("userId").asText()).isEqualTo(ana.id().toString());
        assertThat(first.get("name").asText()).isEqualTo("Ana");
        assertThat(first.get("owner").asBoolean()).isTrue();
        assertThat(first.get("avatarUrl").isNull()).isTrue();
        assertThat(first.get("joinedAt").asText()).endsWith("Z");
        assertThat(body.get(1).get("userId").asText()).isEqualTo(bia.id().toString());
        assertThat(body.get(1).get("owner").asBoolean()).isFalse();
    }

    @Test
    @Tag("events-members.AC-13")
    @Tag("events-members.AV-16")
    @DisplayName("titular sai: 204, Bia vira titular e Ana passa a receber 404")
    void ownerLeavesAndHandsOver() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        leave(ana, eventId).andExpect(status().isNoContent());

        assertThat(ownerOf(eventId)).isEqualTo(bia.id());
        assertThat(members(eventId)).isEqualTo(1);
        as(ana, get("/api/v1/events/" + eventId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
    }

    @Test
    @Tag("events-members.AC-13")
    @Tag("events-members.AV-17")
    @DisplayName("membro não titular sai: 204; Ana segue titular e única membro")
    void nonOwnerLeaves() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        leave(bia, eventId).andExpect(status().isNoContent());

        assertThat(ownerOf(eventId)).isEqualTo(ana.id());
        assertThat(members(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-14")
    @Tag("events-members.AV-18")
    @DisplayName("membro único não sai: 409 LAST_MEMBER e nada muda")
    void lastMemberCannotLeave() throws Exception {
        Person ana = newPerson("Ana");
        UUID eventId = createEvent(ana);

        leave(ana, eventId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LAST_MEMBER"));
        assertThat(members(eventId)).isEqualTo(1);
        assertThat(ownerOf(eventId)).isEqualTo(ana.id());
    }

    @Test
    @Tag("events-members.AC-15")
    @Tag("events-members.AV-19")
    @DisplayName("não membro e evento inexistente → 404 EVENT_NOT_FOUND em convite, revogação, membros e saída")
    void nonMemberGets404() throws Exception {
        Person ana = newPerson("Ana");
        Person carla = newPerson("Carla");
        UUID eventId = createEvent(ana);

        for (UUID id : List.of(eventId, UUID.randomUUID())) {
            for (ResultActions r : List.of(
                    createInvite(carla, id),
                    as(carla, delete("/api/v1/events/" + id + "/invites")),
                    as(carla, get("/api/v1/events/" + id + "/members")),
                    leave(carla, id))) {
                r.andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
            }
        }
        assertThat(invites(eventId)).isZero();
        assertThat(members(eventId)).isEqualTo(1);
    }

    @Test
    @Tag("events-members.AC-15")
    @Tag("events-members.AV-20")
    @DisplayName("as seis rotas sem token → 401")
    void routesRequireToken() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/api/v1/events/" + id + "/invites")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/events/" + id + "/invites")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/invites/qualquer")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/invites/qualquer/accept")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/events/" + id + "/members")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/events/" + id + "/members/me")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ exclusão de conta

    private ResultActions deleteAccount(Person p) throws Exception {
        return as(
                p,
                delete("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\"}"));
    }

    @Test
    @Tag("events-members.AC-16")
    @Tag("events-members.AV-21")
    @DisplayName("titular com parceira não exclui a conta (409); depois de sair, 204 e Bia titular")
    void ownerDeletesAccountAfterLeaving() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        deleteAccount(ana)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_OWNS_EVENTS"));
        leave(ana, eventId).andExpect(status().isNoContent());
        deleteAccount(ana).andExpect(status().isNoContent());

        assertThat(ownerOf(eventId)).isEqualTo(bia.id());
        assertThat(count("SELECT count(*) FROM users WHERE id = ?", ana.id())).isZero();
    }

    @Test
    @Tag("events-members.AC-16")
    @Tag("events-members.AV-22")
    @DisplayName("membro não titular exclui a conta: 204; o evento segue com Ana titular e única membro")
    void nonOwnerDeletesAccount() throws Exception {
        Person ana = newPerson("Ana");
        Person bia = newPerson("Bia");
        UUID eventId = coupleEvent(ana, bia);

        deleteAccount(bia).andExpect(status().isNoContent());

        assertThat(ownerOf(eventId)).isEqualTo(ana.id());
        assertThat(members(eventId)).isEqualTo(1);
    }
}
