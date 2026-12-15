package com.auxiliocasamento.tasks.api;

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

/** Contrato HTTP do núcleo de tarefas (spec tasks.md §3 a §5). */
@SpringBootTest
@AutoConfigureMockMvc
class TaskControllerIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "tasks-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        String token = json(result).get("accessToken").asText();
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

    private void addMember(UUID eventId, UUID userId) {
        jdbc.update("INSERT INTO event_members (event_id, user_id, role) VALUES (?, ?, 'OWNER')", eventId, userId);
    }

    private MvcResult createTask(Person person, UUID eventId, String body) throws Exception {
        return mvc.perform(post("/api/v1/events/" + eventId + "/tasks")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("tasks-core.AC-02")
    @Tag("tasks-core.AC-04")
    @Tag("tasks-core.AV-02")
    @Tag("tasks-core.AV-04")
    @DisplayName("cria tarefa e consulta detalhe e atraso")
    void createAndGet() throws Exception {
        Person owner = newPerson();
        Person assignee = newPerson();
        UUID eventId = newEvent(owner);
        addMember(eventId, assignee.id());

        MvcResult created = createTask(
                owner,
                eventId,
                "{\"title\":\"Reservar buffet\",\"assigneeId\":\"" + assignee.id()
                        + "\",\"dueDate\":\"2027-06-14\",\"status\":\"TODO\",\"priority\":\"HIGH\"}");
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        UUID taskId = UUID.fromString(json(created).get("id").asText());
        assertThat(json(created).get("assignee").get("name").asText()).isEqualTo("Ana");

        MvcResult detail = mvc.perform(get("/api/v1/events/" + eventId + "/tasks/" + taskId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();
        assertThat(detail.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(detail).get("overdue").asBoolean()).isFalse();

        UUID lateId = UUID.fromString(json(createTask(
                        owner,
                        eventId,
                        "{\"title\":\"Tarefa atrasada\",\"dueDate\":\"2020-01-01\",\"status\":\"TODO\",\"priority\":\"LOW\"}"))
                .get("id")
                .asText());
        MvcResult late = mvc.perform(get("/api/v1/events/" + eventId + "/tasks/" + lateId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();
        assertThat(json(late).get("overdue").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM tasks WHERE id = ?", String.class, lateId))
                .isEqualTo("TODO");
    }

    @Test
    @Tag("tasks-core.AC-02")
    @Tag("tasks-core.AV-02")
    @DisplayName("entradas inválidas respondem 422 sem gravar")
    void invalidCreate() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);

        MvcResult blank = createTask(person, eventId, "{\"title\":\"  \",\"status\":\"TODO\",\"priority\":\"MEDIUM\"}");
        MvcResult noStatus = createTask(person, eventId, "{\"title\":\"Tarefa\",\"priority\":\"MEDIUM\"}");
        MvcResult stranger = createTask(
                person,
                eventId,
                "{\"title\":\"Tarefa\",\"assigneeId\":\"" + UUID.randomUUID()
                        + "\",\"status\":\"TODO\",\"priority\":\"MEDIUM\"}");

        assertThat(blank.getResponse().getStatus()).isEqualTo(422);
        assertThat(noStatus.getResponse().getStatus()).isEqualTo(422);
        assertThat(stranger.getResponse().getStatus()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks WHERE event_id = ?", Integer.class, eventId))
                .isZero();
    }

    @Test
    @Tag("tasks-core.AC-03")
    @Tag("tasks-core.AV-03")
    @DisplayName("listagem com filtros, paginação e sort")
    void listFilters() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        createTask(
                person,
                eventId,
                "{\"title\":\"A\",\"status\":\"TODO\",\"priority\":\"HIGH\",\"dueDate\":\"2027-01-02\"}");
        createTask(
                person,
                eventId,
                "{\"title\":\"B\",\"status\":\"IN_PROGRESS\",\"priority\":\"LOW\",\"dueDate\":\"2027-01-01\"}");
        createTask(person, eventId, "{\"title\":\"C\",\"status\":\"DONE\",\"priority\":\"MEDIUM\"}");

        MvcResult filtered = mvc.perform(get("/api/v1/events/" + eventId + "/tasks?status=TODO&sort=dueDate,asc")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(filtered.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(filtered).get("data");
        assertThat(data.size()).isEqualTo(1);
        assertThat(data.get(0).get("title").asText()).isEqualTo("A");

        MvcResult invalid = mvc.perform(get("/api/v1/events/" + eventId + "/tasks?sort=title,asc")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(invalid.getResponse().getStatus()).isEqualTo(400);

        MvcResult tooBig = mvc.perform(get("/api/v1/events/" + eventId + "/tasks?size=101")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(tooBig.getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    @Tag("tasks-core.AC-05")
    @Tag("tasks-core.AV-05")
    @DisplayName("tarefa DONE: reabrir funciona; outra alteração responde 409")
    void doneImmutable() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID taskId = UUID.fromString(
                json(createTask(person, eventId, "{\"title\":\"Feita\",\"status\":\"DONE\",\"priority\":\"MEDIUM\"}"))
                        .get("id")
                        .asText());

        MvcResult rejected = mvc.perform(patch("/api/v1/events/" + eventId + "/tasks/" + taskId)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mudar\"}"))
                .andReturn();
        assertThat(rejected.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(rejected).get("error").get("code").asText()).isEqualTo("TASK_DONE_IMMUTABLE");

        MvcResult reopened = mvc.perform(patch("/api/v1/events/" + eventId + "/tasks/" + taskId)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"TODO\"}"))
                .andReturn();
        assertThat(reopened.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(reopened).get("status").asText()).isEqualTo("TODO");
    }

    @Test
    @Tag("tasks-core.AC-06")
    @Tag("tasks-core.AV-06")
    @DisplayName("excluir tarefa e tentar excluir de outro evento")
    void deleteTask() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID taskId = UUID.fromString(
                json(createTask(owner, eventId, "{\"title\":\"Apagar\",\"status\":\"TODO\",\"priority\":\"LOW\"}"))
                        .get("id")
                        .asText());

        MvcResult foreign = mvc.perform(delete("/api/v1/events/" + newEvent(other) + "/tasks/" + taskId)
                        .header("Authorization", "Bearer " + other.token()))
                .andReturn();
        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);

        MvcResult deleted = mvc.perform(delete("/api/v1/events/" + eventId + "/tasks/" + taskId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();
        assertThat(deleted.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks WHERE id = ?", Integer.class, taskId))
                .isZero();
    }

    @Test
    @Tag("tasks-core.AC-07")
    @Tag("tasks-core.AV-07")
    @DisplayName("métricas com contadores e próximas tarefas")
    void metrics() throws Exception {
        Person owner = newPerson();
        Person assignee = newPerson();
        UUID eventId = newEvent(owner);
        addMember(eventId, assignee.id());
        createTask(owner, eventId, "{\"title\":\"Feita\",\"status\":\"DONE\",\"priority\":\"MEDIUM\"}");
        createTask(owner, eventId, "{\"title\":\"Em andamento\",\"status\":\"IN_PROGRESS\",\"priority\":\"HIGH\"}");
        createTask(
                owner,
                eventId,
                "{\"title\":\"Atrasada\",\"status\":\"TODO\",\"priority\":\"HIGH\",\"dueDate\":\"2020-01-01\"}");
        createTask(
                owner,
                eventId,
                "{\"title\":\"Próxima\",\"assigneeId\":\"" + assignee.id()
                        + "\",\"status\":\"TODO\",\"priority\":\"MEDIUM\",\"dueDate\":\"2027-02-01\"}");

        MvcResult result = mvc.perform(get("/api/v1/events/" + eventId + "/tasks/metrics")
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("total").asInt()).isEqualTo(4);
        assertThat(body.get("done").asInt()).isEqualTo(1);
        assertThat(body.get("inProgress").asInt()).isEqualTo(1);
        assertThat(body.get("todo").asInt()).isEqualTo(2);
        assertThat(body.get("overdue").asInt()).isEqualTo(1);
        assertThat(body.get("upcoming").size()).isEqualTo(1);
        assertThat(body.get("upcoming").get(0).get("assignee").get("name").asText())
                .isEqualTo("Ana");
    }

    @Test
    @Tag("tasks-core.AC-08")
    @Tag("tasks-core.AV-08")
    @DisplayName("sem token responde 401; não membro responde 404")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);

        MvcResult anonymous =
                mvc.perform(get("/api/v1/events/" + eventId + "/tasks")).andReturn();
        MvcResult denied = mvc.perform(
                        get("/api/v1/events/" + eventId + "/tasks").header("Authorization", "Bearer " + other.token()))
                .andReturn();

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(denied).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
    }
}
