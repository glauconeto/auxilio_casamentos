package com.auxiliocasamento.events.api;

import com.auxiliocasamento.users.api.EventOwnershipQuery;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP de {@code /api/v1/events} (spec {@code events.md} §4 a §7;
 * {@code api.md} §4). Roda contra o Docker Compose (Postgres + Redis + Flyway).
 *
 * <p>Cada pessoa é registrada com e-mail e {@code X-Forwarded-For} próprios;
 * membros com outros papéis são inseridos direto no banco, porque a rota de
 * membros ainda não existe.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EventControllerIT {

    private static final String PASSWORD = "senha-secreta-1";
    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EventOwnershipQuery ownershipQuery;

    @Autowired
    private DeletedEventProbe probe;

    /** Listener síncrono de teste: registra se a linha do evento ainda existia ao receber o evento. */
    static class DeletedEventProbe {
        private final JdbcTemplate jdbc;
        final Map<UUID, Integer> rowsSeen = new ConcurrentHashMap<>();

        DeletedEventProbe(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @EventListener
        void on(EventDeletedEvent event) {
            Integer rows = jdbc.queryForObject("SELECT count(*) FROM events WHERE id = ?", Integer.class, event.eventId());
            rowsSeen.put(event.eventId(), rows);
        }
    }

    @TestConfiguration
    static class ProbeConfig {
        @Bean
        DeletedEventProbe deletedEventProbe(JdbcTemplate jdbc) {
            return new DeletedEventProbe(jdbc);
        }
    }

    private record Person(UUID id, String token) {
    }

    // ---------------------------------------------------------------- helpers

    private Person newPerson() throws Exception {
        String email = "ev-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana Silva\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new Person(id, token);
    }

    private ResultActions postEvent(String token, String body) throws Exception {
        return mvc.perform(post("/api/v1/events")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private UUID createEvent(Person person, String title) throws Exception {
        return createWithBody(person, "{\"title\":\"" + title + "\"}");
    }

    private UUID createEvent(Person person, String title, LocalDate date) throws Exception {
        return createWithBody(person, "{\"title\":\"" + title + "\",\"weddingDate\":\"" + date + "\"}");
    }

    private UUID createWithBody(Person person, String body) throws Exception {
        MvcResult result = postEvent(person.token(), body).andExpect(status().isCreated()).andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private ResultActions getEvent(String token, Object id) throws Exception {
        return mvc.perform(get("/api/v1/events/" + id).header("Authorization", "Bearer " + token));
    }

    private ResultActions listEvents(String token, String query) throws Exception {
        return mvc.perform(get("/api/v1/events" + query).header("Authorization", "Bearer " + token));
    }

    private ResultActions patchEvent(String token, Object id, String body) throws Exception {
        return mvc.perform(patch("/api/v1/events/" + id)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions deleteEvent(String token, Object id) throws Exception {
        return mvc.perform(delete("/api/v1/events/" + id).header("Authorization", "Bearer " + token));
    }

    private void addMember(UUID eventId, UUID userId, String role) {
        jdbc.update("INSERT INTO event_members (event_id, user_id, role) VALUES (?, ?, ?)", eventId, userId, role);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private List<String> titles(JsonNode page) {
        List<String> titles = new ArrayList<>();
        page.get("data").forEach(e -> titles.add(e.get("title").asText()));
        return titles;
    }

    private Map<String, Object> eventRow(UUID id) {
        return jdbc.queryForMap("SELECT owner_id, title, description, wedding_date, updated_at FROM events WHERE id = ?", id);
    }

    private int eventCount(UUID ownerId) {
        return jdbc.queryForObject("SELECT count(*) FROM events WHERE owner_id = ?", Integer.class, ownerId);
    }

    private static String repeat(int n) {
        return "x".repeat(n);
    }

    // ------------------------------------------------------------------ criação

    @Test
    @Tag("events-core.AC-01")
    @Tag("events-core.AC-03")
    @Tag("events-core.AC-04")
    @Tag("events-core.AV-01")
    @DisplayName("POST /events → 201 com sete campos, título aparado; titular e membro OWNER no banco")
    void createEvent() throws Exception {
        Person ana = newPerson();
        LocalDate date = LocalDate.now(SAO_PAULO).plusDays(30);

        MvcResult result = postEvent(ana.token(),
                "{\"title\":\"  Casamento Ana e Bia  \",\"description\":\"Sítio\",\"weddingDate\":\"" + date + "\"}")
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = json(result);

        List<String> fields = new ArrayList<>();
        body.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder(
                "id", "title", "description", "weddingDate", "daysUntilWedding", "locations", "createdAt");
        assertThat(body.get("title").asText()).isEqualTo("Casamento Ana e Bia");
        assertThat(body.get("description").asText()).isEqualTo("Sítio");
        assertThat(body.get("weddingDate").asText()).isEqualTo(date.toString());
        assertThat(body.get("daysUntilWedding").asInt()).isEqualTo(30);
        assertThat(body.get("locations").isArray()).isTrue();
        assertThat(body.get("locations")).isEmpty();
        assertThat(body.get("createdAt").asText()).endsWith("Z");

        UUID id = UUID.fromString(body.get("id").asText());
        getEvent(ana.token(), id).andExpect(jsonPath("$.createdAt").value(body.get("createdAt").asText()));
        assertThat(eventRow(id).get("owner_id")).isEqualTo(ana.id());
        assertThat(eventRow(id).get("title")).isEqualTo("Casamento Ana e Bia");
        assertThat(jdbc.queryForObject(
                "SELECT role FROM event_members WHERE event_id = ? AND user_id = ?", String.class, id, ana.id()))
                .isEqualTo("OWNER");
    }

    @Test
    @Tag("events-core.AC-02")
    @Tag("events-core.AV-02")
    @DisplayName("POST /events sem título, título nulo, em branco, 256 caracteres ou descrição de 1001 → 422; nada criado")
    void createEventValidation() throws Exception {
        Person ana = newPerson();
        List<String> bodies = List.of(
                "{}",
                "{\"title\":null}",
                "{\"title\":\"   \"}",
                "{\"title\":\"" + repeat(256) + "\"}",
                "{\"title\":\"Ok\",\"description\":\"" + repeat(1001) + "\"}");

        for (String body : bodies) {
            postEvent(ana.token(), body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        }
        assertThat(eventCount(ana.id())).isZero();
    }

    @Test
    @Tag("events-core.AC-02")
    @Tag("events-core.AV-03")
    @DisplayName("POST /events com weddingDate fora de AAAA-MM-DD → 400 MALFORMED_REQUEST")
    void createEventWithBadDate() throws Exception {
        Person ana = newPerson();

        postEvent(ana.token(), "{\"title\":\"Casamento\",\"weddingDate\":\"14/06/2027\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        assertThat(eventCount(ana.id())).isZero();
    }

    @Test
    @Tag("events-core.AC-03")
    @Tag("events-core.AV-05")
    @DisplayName("data passada é aceita na criação e na alteração; daysUntilWedding negativo; sem data → null")
    void pastDateAccepted() throws Exception {
        Person ana = newPerson();
        LocalDate past = LocalDate.now(SAO_PAULO).minusDays(3);

        UUID id = createEvent(ana, "Passado", past);
        getEvent(ana.token(), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.daysUntilWedding").value(-3));

        patchEvent(ana.token(), id, "{\"weddingDate\":\"" + past.minusDays(1) + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysUntilWedding").value(-4));

        UUID semData = createEvent(ana, "Sem data");
        getEvent(ana.token(), semData).andExpect(status().isOk())
                .andExpect(jsonPath("$.daysUntilWedding").value((Object) null))
                .andExpect(jsonPath("$.weddingDate").value((Object) null));
    }

    @Test
    @Tag("events-core.AC-06")
    @Tag("events-core.AV-07")
    @DisplayName("POST /events com token de conta removida → 401 INVALID_TOKEN; nenhum evento")
    void createEventWithDeletedAccount() throws Exception {
        Person ana = newPerson();
        jdbc.update("DELETE FROM users WHERE id = ?", ana.id());

        postEvent(ana.token(), "{\"title\":\"Casamento\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        assertThat(eventCount(ana.id())).isZero();
    }

    // ------------------------------------------------------------------ listagem

    @Test
    @Tag("events-core.AC-07")
    @Tag("events-core.AV-08")
    @DisplayName("GET /events → só os eventos da pessoa, do mais recente ao mais antigo, com meta completo")
    void listOwnEventsNewestFirst() throws Exception {
        Person ana = newPerson();
        Person bia = newPerson();
        createEvent(ana, "Primeiro");
        createEvent(ana, "Segundo");
        createEvent(ana, "Terceiro");
        createEvent(bia, "De Bia");

        MvcResult result = listEvents(ana.token(), "").andExpect(status().isOk()).andReturn();
        JsonNode page = json(result);

        assertThat(titles(page)).containsExactly("Terceiro", "Segundo", "Primeiro");
        JsonNode meta = page.get("meta");
        assertThat(meta.get("page").asInt()).isZero();
        assertThat(meta.get("size").asInt()).isEqualTo(20);
        assertThat(meta.get("total").asLong()).isEqualTo(3);
        assertThat(meta.get("totalPages").asInt()).isEqualTo(1);
        assertThat(meta.get("hasNext").asBoolean()).isFalse();
        assertThat(meta.get("hasPrevious").asBoolean()).isFalse();
    }

    @Test
    @Tag("events-core.AC-07")
    @Tag("events-core.AV-09")
    @DisplayName("GET /events inclui evento de outra pessoa em que a pessoa é COLLABORATOR")
    void listIncludesEventsAsMember() throws Exception {
        Person ana = newPerson();
        Person bia = newPerson();
        UUID deBia = createEvent(bia, "De Bia");
        addMember(deBia, ana.id(), "COLLABORATOR");

        MvcResult result = listEvents(ana.token(), "").andExpect(status().isOk()).andReturn();

        assertThat(titles(json(result))).containsExactly("De Bia");
    }

    @Test
    @Tag("events-core.AC-07")
    @Tag("events-core.AV-10")
    @DisplayName("GET /events?size=2&page=1 com três eventos → um item, hasPrevious, totalPages 2")
    void listSecondPage() throws Exception {
        Person ana = newPerson();
        createEvent(ana, "Primeiro");
        createEvent(ana, "Segundo");
        createEvent(ana, "Terceiro");

        MvcResult result = listEvents(ana.token(), "?size=2&page=1").andExpect(status().isOk()).andReturn();
        JsonNode page = json(result);

        assertThat(titles(page)).containsExactly("Primeiro");
        assertThat(page.get("meta").get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("meta").get("hasNext").asBoolean()).isFalse();
        assertThat(page.get("meta").get("hasPrevious").asBoolean()).isTrue();
    }

    @Test
    @Tag("events-core.AC-08")
    @Tag("events-core.AV-11")
    @DisplayName("sort por título e por data nas duas direções; evento sem data sempre por último")
    void listSorting() throws Exception {
        Person ana = newPerson();
        LocalDate today = LocalDate.now(SAO_PAULO);
        createEvent(ana, "Bravo", today.plusDays(10));
        createEvent(ana, "Charlie");
        createEvent(ana, "Alfa", today.plusDays(20));

        assertThat(titles(json(listEvents(ana.token(), "?sort=title,asc").andReturn())))
                .containsExactly("Alfa", "Bravo", "Charlie");
        assertThat(titles(json(listEvents(ana.token(), "?sort=title").andReturn())))
                .containsExactly("Alfa", "Bravo", "Charlie");
        assertThat(titles(json(listEvents(ana.token(), "?sort=weddingDate,desc").andReturn())))
                .containsExactly("Alfa", "Bravo", "Charlie");
        assertThat(titles(json(listEvents(ana.token(), "?sort=weddingDate,asc").andReturn())))
                .containsExactly("Bravo", "Alfa", "Charlie");
    }

    @Test
    @Tag("events-core.AC-09")
    @Tag("events-core.AV-12")
    @DisplayName("GET /events?size=101 → 400 MAX_PAGE_SIZE_EXCEEDED")
    void listSizeAboveMaximum() throws Exception {
        Person ana = newPerson();

        listEvents(ana.token(), "?size=101")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MAX_PAGE_SIZE_EXCEEDED"));
    }

    @Test
    @Tag("events-core.AC-09")
    @Tag("events-core.AV-13")
    @DisplayName("GET /events com page negativo, size 0, page não inteiro, campo ou direção de sort inválidos → 400 MALFORMED_REQUEST")
    void listInvalidParameters() throws Exception {
        Person ana = newPerson();

        for (String query : List.of("?page=-1", "?size=0", "?page=abc", "?size=1.5",
                "?sort=ownerId,asc", "?sort=title,up", "?sort=")) {
            listEvents(ana.token(), query)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
        }
    }

    // ------------------------------------------------------------------ detalhe e autorização

    @Test
    @Tag("events-core.AC-10")
    @Tag("events-core.AV-14")
    @DisplayName("GET /events/{id} → 200 para OWNER, ASSESSOR e COLLABORATOR")
    void getEventByMembers() throws Exception {
        Person owner = newPerson();
        Person assessor = newPerson();
        Person collaborator = newPerson();
        UUID id = createEvent(owner, "Casamento");
        addMember(id, assessor.id(), "ASSESSOR");
        addMember(id, collaborator.id(), "COLLABORATOR");

        for (Person p : List.of(owner, assessor, collaborator)) {
            getEvent(p.token(), id)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id.toString()))
                    .andExpect(jsonPath("$.title").value("Casamento"));
        }
    }

    @Test
    @Tag("events-core.AC-10")
    @Tag("events-core.AV-15")
    @DisplayName("GET /events/{id} por VENDOR → 403 INSUFFICIENT_ROLE")
    void getEventByVendor() throws Exception {
        Person owner = newPerson();
        Person vendor = newPerson();
        UUID id = createEvent(owner, "Casamento");
        addMember(id, vendor.id(), "VENDOR");

        getEvent(vendor.token(), id)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_ROLE"));
    }

    @Test
    @Tag("events-core.AC-11")
    @Tag("events-core.AV-16")
    @DisplayName("GET/PATCH/DELETE de evento inexistente ou alheio → 404 EVENT_NOT_FOUND com o mesmo corpo")
    void notFoundForMissingAndForeignEvents() throws Exception {
        Person ana = newPerson();
        Person bia = newPerson();
        UUID deBia = createEvent(bia, "De Bia");
        Map<String, Object> before = eventRow(deBia);

        for (UUID id : List.of(UUID.randomUUID(), deBia)) {
            String getBody = getEvent(ana.token(), id).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"))
                    .andReturn().getResponse().getContentAsString();
            String patchBody = patchEvent(ana.token(), id, "{\"title\":\"Invadido\"}").andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();
            String deleteBody = deleteEvent(ana.token(), id).andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();
            assertThat(patchBody).isEqualTo(getBody);
            assertThat(deleteBody).isEqualTo(getBody);
        }
        String missing = getEvent(ana.token(), UUID.randomUUID()).andReturn().getResponse().getContentAsString();
        String foreign = getEvent(ana.token(), deBia).andReturn().getResponse().getContentAsString();
        assertThat(foreign).isEqualTo(missing);
        assertThat(eventRow(deBia)).isEqualTo(before);
    }

    @Test
    @Tag("events-core.AC-11")
    @Tag("events-core.AV-17")
    @DisplayName("GET /events/nao-e-uuid → 400 MALFORMED_REQUEST")
    void invalidUuid() throws Exception {
        Person ana = newPerson();

        getEvent(ana.token(), "nao-e-uuid")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    // ------------------------------------------------------------------ alteração

    @Test
    @Tag("events-core.AC-12")
    @Tag("events-core.AV-18")
    @DisplayName("PATCH pelo OWNER: título aparado e demais preservados; null remove descrição e data")
    void patchPreservesAndClears() throws Exception {
        Person ana = newPerson();
        LocalDate date = LocalDate.now(SAO_PAULO).plusDays(100);
        UUID id = createWithBody(ana, "{\"title\":\"Antigo\",\"description\":\"Sítio\",\"weddingDate\":\"" + date + "\"}");

        patchEvent(ana.token(), id, "{\"title\":\" Novo \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Novo"))
                .andExpect(jsonPath("$.description").value("Sítio"))
                .andExpect(jsonPath("$.weddingDate").value(date.toString()));

        patchEvent(ana.token(), id, "{\"description\":null,\"weddingDate\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Novo"))
                .andExpect(jsonPath("$.description").value((Object) null))
                .andExpect(jsonPath("$.weddingDate").value((Object) null))
                .andExpect(jsonPath("$.daysUntilWedding").value((Object) null));

        Map<String, Object> row = eventRow(id);
        assertThat(row.get("title")).isEqualTo("Novo");
        assertThat(row.get("description")).isNull();
        assertThat(row.get("wedding_date")).isNull();
    }

    @Test
    @Tag("events-core.AC-12")
    @Tag("events-core.AV-19")
    @DisplayName("PATCH com título nulo, em branco ou descrição de 1001 → 422; o evento não muda")
    void patchValidation() throws Exception {
        Person ana = newPerson();
        UUID id = createWithBody(ana, "{\"title\":\"Casamento\",\"description\":\"Sítio\"}");
        Map<String, Object> before = eventRow(id);

        for (String body : List.of(
                "{\"title\":null}",
                "{\"title\":\"  \"}",
                "{\"title\":\"" + repeat(256) + "\"}",
                "{\"description\":\"" + repeat(1001) + "\"}",
                "{\"title\":\"Ok\",\"description\":\"" + repeat(1001) + "\"}")) {
            patchEvent(ana.token(), id, body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        }
        assertThat(eventRow(id)).isEqualTo(before);
    }

    @Test
    @Tag("events-core.AC-12")
    @Tag("events-core.AV-20")
    @DisplayName("PATCH ignora id e ownerId; repetir os mesmos valores não avança updated_at")
    void patchIgnoresForeignFieldsAndKeepsUpdatedAt() throws Exception {
        Person ana = newPerson();
        Person bia = newPerson();
        UUID id = createEvent(ana, "Casamento");

        patchEvent(ana.token(), id, "{\"id\":\"" + UUID.randomUUID() + "\",\"ownerId\":\"" + bia.id() + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
        assertThat(eventRow(id).get("owner_id")).isEqualTo(ana.id());

        OffsetDateTime before = jdbc.queryForObject("SELECT updated_at FROM events WHERE id = ?", OffsetDateTime.class, id);
        patchEvent(ana.token(), id, "{\"title\":\"Casamento\",\"description\":null,\"weddingDate\":null}")
                .andExpect(status().isOk());
        OffsetDateTime after = jdbc.queryForObject("SELECT updated_at FROM events WHERE id = ?", OffsetDateTime.class, id);
        assertThat(after).isEqualTo(before);
    }

    @Test
    @Tag("events-core.AC-13")
    @Tag("events-core.AV-21")
    @DisplayName("PATCH e DELETE por ASSESSOR, COLLABORATOR e VENDOR → 403 INSUFFICIENT_ROLE; evento intacto")
    void patchAndDeleteNeedOwner() throws Exception {
        Person owner = newPerson();
        UUID id = createEvent(owner, "Casamento");
        List<Person> others = new ArrayList<>();
        for (String role : List.of("ASSESSOR", "COLLABORATOR", "VENDOR")) {
            Person p = newPerson();
            addMember(id, p.id(), role);
            others.add(p);
        }
        Map<String, Object> before = eventRow(id);

        for (Person p : others) {
            patchEvent(p.token(), id, "{\"title\":\"Outro\"}")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_ROLE"));
            deleteEvent(p.token(), id)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_ROLE"));
        }
        assertThat(eventRow(id)).isEqualTo(before);
    }

    // ------------------------------------------------------------------ exclusão

    @Test
    @Tag("events-core.AC-14")
    @Tag("events-core.AV-22")
    @DisplayName("DELETE pelo OWNER → 204; evento e membros somem; GET depois → 404")
    void deleteEventByOwner() throws Exception {
        Person owner = newPerson();
        Person collaborator = newPerson();
        UUID id = createEvent(owner, "Casamento");
        addMember(id, collaborator.id(), "COLLABORATOR");

        deleteEvent(owner.token(), id).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM events WHERE id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM event_members WHERE event_id = ?", Integer.class, id)).isZero();
        getEvent(owner.token(), id)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
    }

    @Test
    @Tag("events-core.AC-15")
    @Tag("events-core.AV-23")
    @DisplayName("EventDeletedEvent chega a listener síncrono antes do DELETE: a linha ainda existe")
    void deletedEventPublishedBeforeDelete() throws Exception {
        Person owner = newPerson();
        UUID id = createEvent(owner, "Casamento");

        deleteEvent(owner.token(), id).andExpect(status().isNoContent());

        assertThat(probe.rowsSeen).containsEntry(id, 1);
    }

    @Test
    @Tag("events-core.AC-16")
    @Tag("events-core.AV-24")
    @DisplayName("as cinco rotas de /events sem token → 401")
    void routesRequireToken() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/v1/events")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/events/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/events/" + id).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/events/" + id)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ titularidade

    @Test
    @Tag("events-core.AC-17")
    @Tag("events-core.AV-25")
    @DisplayName("titular com evento criado pela API não exclui a conta (409); depois de apagar o evento → 204")
    void ownerCannotDeleteAccountUntilEventIsDeleted() throws Exception {
        Person owner = newPerson();
        UUID id = createEvent(owner, "Casamento");
        String body = "{\"password\":\"" + PASSWORD + "\"}";

        mvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_OWNS_EVENTS"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, owner.id())).isEqualTo(1);

        deleteEvent(owner.token(), id).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent());
    }

    @Test
    @Tag("events-core.AC-17")
    @Tag("events-core.AV-26")
    @DisplayName("porta EventOwnershipQuery do contexto: titular → true; pessoa sem evento → false")
    void ownershipPort() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        createEvent(owner, "Casamento");

        assertThat(ownershipQuery.isOwner(owner.id())).isTrue();
        assertThat(ownershipQuery.isOwner(other.id())).isFalse();
    }
}
