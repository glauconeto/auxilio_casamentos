package com.auxiliocasamento.tasks.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.events.api.TaskMetricsData;
import com.auxiliocasamento.events.api.TaskMetricsQuery;
import com.auxiliocasamento.events.api.UpcomingTaskData;
import com.auxiliocasamento.events.api.UpcomingTasksQuery;
import com.auxiliocasamento.tasks.application.TaskDashboardAdapter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Portas de tarefas consumidas pelo dashboard (spec tasks.md §6). */
@SpringBootTest
@AutoConfigureMockMvc
class TaskDashboardPortsIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private TaskMetricsQuery taskMetricsQuery;

    @Autowired
    private UpcomingTasksQuery upcomingTasksQuery;

    private UUID newEvent(String token) throws Exception {
        MvcResult result = mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/events")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\"}"))
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private String newToken() throws Exception {
        String email = "ports-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private void createTask(String token, UUID eventId, String body) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/events/" + eventId + "/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    @Test
    @Tag("tasks-dashboard.AC-01")
    @Tag("tasks-dashboard.AV-01")
    @DisplayName("portas devolvem contadores e próximas tarefas coerentes com a API")
    void ports() throws Exception {
        String token = newToken();
        UUID eventId = newEvent(token);
        createTask(token, eventId, "{\"title\":\"Feita\",\"status\":\"DONE\",\"priority\":\"MEDIUM\"}");
        createTask(token, eventId, "{\"title\":\"Em andamento\",\"status\":\"IN_PROGRESS\",\"priority\":\"HIGH\"}");
        createTask(
                token,
                eventId,
                "{\"title\":\"Atrasada\",\"status\":\"TODO\",\"priority\":\"HIGH\",\"dueDate\":\"2020-01-01\"}");
        createTask(
                token,
                eventId,
                "{\"title\":\"Próxima\",\"status\":\"TODO\",\"priority\":\"MEDIUM\",\"dueDate\":\"2027-02-01\"}");

        TaskMetricsData metrics = taskMetricsQuery.getMetrics(eventId);
        assertThat(metrics.total()).isEqualTo(4);
        assertThat(metrics.done()).isEqualTo(1);
        assertThat(metrics.inProgress()).isEqualTo(1);
        assertThat(metrics.todo()).isEqualTo(2);
        assertThat(metrics.overdue()).isEqualTo(1);

        List<UpcomingTaskData> upcoming = upcomingTasksQuery.getUpcoming(eventId, 5);
        assertThat(upcoming).hasSize(1);
        assertThat(upcoming.get(0).title()).isEqualTo("Próxima");
        assertThat(upcoming.get(0).dueDate()).isEqualTo(java.time.LocalDate.of(2027, 2, 1));
    }

    @Test
    @Tag("tasks-dashboard.AC-02")
    @Tag("tasks-dashboard.AV-02")
    @DisplayName("existe uma única implementação por porta, a do tasks")
    void singleAdapterBeans() {
        Map<String, TaskMetricsQuery> metrics = context.getBeansOfType(TaskMetricsQuery.class);
        assertThat(metrics).hasSize(1);
        assertThat(metrics.values()).allSatisfy(bean -> assertThat(bean).isInstanceOf(TaskDashboardAdapter.class));

        Map<String, UpcomingTasksQuery> upcoming = context.getBeansOfType(UpcomingTasksQuery.class);
        assertThat(upcoming).hasSize(1);
        assertThat(upcoming.values()).allSatisfy(bean -> assertThat(bean).isInstanceOf(TaskDashboardAdapter.class));
    }
}
