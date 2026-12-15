package com.auxiliocasamento.events.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Dashboard com tarefas reais (spec events.md §5; tasks.md §6). */
@SpringBootTest
@AutoConfigureMockMvc
class EventDashboardTasksIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "dash-tasks-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        String token = json(result).get("accessToken").asText();
        return new Person(UUID.randomUUID(), token);
    }

    private UUID newEvent(Person person) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Casamento\"}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private void createTask(Person person, UUID eventId, String body) throws Exception {
        mvc.perform(post("/api/v1/events/" + eventId + "/tasks")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("tasks-dashboard.AC-04")
    @Tag("tasks-dashboard.AV-04")
    @DisplayName("dashboard devolve próximas tarefas reais e alerta de atraso")
    void dashboardWithTasks() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        createTask(
                person,
                eventId,
                "{\"title\":\"Atrasada\",\"status\":\"TODO\",\"priority\":\"HIGH\",\"dueDate\":\"2020-01-01\"}");
        createTask(
                person,
                eventId,
                "{\"title\":\"Próxima\",\"status\":\"TODO\",\"priority\":\"MEDIUM\",\"dueDate\":\"2027-02-01\"}");

        MvcResult result = mvc.perform(get("/api/v1/events/" + eventId + "/dashboard")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("upcomingTasks").size()).isEqualTo(1);
        assertThat(body.get("upcomingTasks").get(0).get("title").asText()).isEqualTo("Próxima");
        assertThat(body.get("alerts").toString()).contains("TASK_OVERDUE");
    }

    @Test
    @Tag("tasks-dashboard.AC-04")
    @Tag("tasks-dashboard.AV-04")
    @DisplayName("sem token 401; não membro 404")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);

        MvcResult anonymous =
                mvc.perform(get("/api/v1/events/" + eventId + "/dashboard")).andReturn();
        MvcResult denied = mvc.perform(get("/api/v1/events/" + eventId + "/dashboard")
                        .header("Authorization", "Bearer " + other.token()))
                .andReturn();

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(denied).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
    }
}
