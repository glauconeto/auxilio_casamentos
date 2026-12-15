package com.auxiliocasamento.budget.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contrato HTTP de categorias e resumo do orçamento (spec budget.md §3 a §5). */
@SpringBootTest
@AutoConfigureMockMvc
class BudgetControllerIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "budget-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                .andReturn();
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
        return new Person(id, json(result).get("accessToken").asText());
    }

    private UUID newEvent(Person person) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Casamento\"}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private MvcResult createCategory(Person person, UUID eventId, String body) throws Exception {
        return mvc.perform(post("/api/v1/events/" + eventId + "/budget/categories")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private UUID createCategoryId(Person person, UUID eventId, String name, String planned) throws Exception {
        return createCategoryId(person, eventId, name, planned, 0);
    }

    private UUID createCategoryId(Person person, UUID eventId, String name, String planned, int order)
            throws Exception {
        return UUID.fromString(json(createCategory(
                        person,
                        eventId,
                        "{\"name\":\"" + name + "\",\"plannedAmount\":" + planned + ",\"sortOrder\":" + order + "}"))
                .get("id")
                .asText());
    }

    private void createExpense(Person person, UUID eventId, String body) throws Exception {
        mvc.perform(post("/api/v1/events/" + eventId + "/expenses")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("budget-core.AC-02")
    @Tag("budget-core.AV-02")
    @DisplayName("criar categoria válida e recusar nome em branco e planejado negativo")
    void createCategory() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);

        MvcResult created = createCategory(
                person, eventId, "{\"name\":\"  Recepção  \",\"plannedAmount\":20000.00,\"color\":\"#3B82F6\"}");
        MvcResult blank = createCategory(person, eventId, "{\"name\":\"   \",\"plannedAmount\":100}");
        MvcResult negative = createCategory(person, eventId, "{\"name\":\"Outros\",\"plannedAmount\":-1}");

        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        assertThat(json(created).get("name").asText()).isEqualTo("Recepção");
        assertThat(json(created).get("spentAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(json(created).get("overBudget").asBoolean()).isFalse();
        assertThat(blank.getResponse().getStatus()).isEqualTo(422);
        assertThat(negative.getResponse().getStatus()).isEqualTo(422);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM budget_categories WHERE event_id = ?", Integer.class, eventId))
                .isEqualTo(1);
    }

    @Test
    @Tag("budget-core.AC-03")
    @Tag("budget-core.AV-03")
    @DisplayName("resumo soma PAID e PENDING, calcula percentual e traz despesas a vencer")
    void summary() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID first = createCategoryId(person, eventId, "Recepção", "1000", 0);
        UUID second = createCategoryId(person, eventId, " Vestuário ", "500", 1);
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + first
                        + "\",\"description\":\"Degustação\",\"amount\":200,\"expenseDate\":\"2026-11-01\",\"status\":\"PAID\"}");
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + first
                        + "\",\"description\":\"Buffet\",\"amount\":300,\"expenseDate\":\"2026-11-05\",\"dueDate\":\""
                        + LocalDate.now().plusDays(3) + "\",\"status\":\"PENDING\"}");
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + second
                        + "\",\"description\":\"Vestido\",\"amount\":100,\"expenseDate\":\"2026-11-06\",\"dueDate\":\"2020-01-01\",\"status\":\"PENDING\"}");

        MvcResult result = mvc.perform(get("/api/v1/events/" + eventId + "/budget")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = json(result);
        assertThat(body.get("totalPlanned").decimalValue()).isEqualByComparingTo("1500");
        assertThat(body.get("totalSpent").decimalValue()).isEqualByComparingTo("600");
        assertThat(body.get("totalRemaining").decimalValue()).isEqualByComparingTo("900");
        assertThat(body.get("percentUsed").asInt()).isEqualTo(40);
        assertThat(body.get("categories").size()).isEqualTo(2);
        assertThat(body.get("categories").get(0).get("name").asText()).isEqualTo("Recepção");
        assertThat(body.get("categories").get(0).get("spentAmount").decimalValue())
                .isEqualByComparingTo("500");
        assertThat(body.get("upcomingDue").size()).isEqualTo(1);
        assertThat(body.get("upcomingDue").get(0).get("description").asText()).isEqualTo("Buffet");
    }

    @Test
    @Tag("budget-core.AC-04")
    @Tag("budget-core.AC-05")
    @Tag("budget-core.AV-04")
    @DisplayName("atualizar categoria, remover vazia e recusar remoção com despesas")
    void updateAndDelete() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID category = createCategoryId(person, eventId, "Música", "800");
        UUID otherEvent = newEvent(person);
        UUID otherCategory = createCategoryId(person, otherEvent, "Convites", "100");
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + category
                        + "\",\"description\":\"DJ\",\"amount\":400,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}");

        MvcResult patched = mvc.perform(patch("/api/v1/events/" + eventId + "/budget/categories/" + category)
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Som e luz\",\"color\":\"#FF0000\"}"))
                .andReturn();
        assertThat(patched.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(patched).get("name").asText()).isEqualTo("Som e luz");

        MvcResult conflict = mvc.perform(delete("/api/v1/events/" + eventId + "/budget/categories/" + category)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(conflict.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(conflict).get("error").get("code").asText()).isEqualTo("BUDGET_CATEGORY_HAS_EXPENSES");
        assertThat(json(conflict).get("error").get("details").size()).isEqualTo(1);
        assertThat(json(conflict)
                        .get("error")
                        .get("details")
                        .get(0)
                        .get("description")
                        .asText())
                .isEqualTo("DJ");

        MvcResult foreign = mvc.perform(delete("/api/v1/events/" + eventId + "/budget/categories/" + otherCategory)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);

        MvcResult removed = mvc.perform(delete("/api/v1/events/" + otherEvent + "/budget/categories/" + otherCategory)
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(removed.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM budget_categories WHERE id = ?", Integer.class, otherCategory))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM budget_categories WHERE id = ?", Integer.class, category))
                .isEqualTo(1);
    }

    @Test
    @Tag("budget-core.AC-10")
    @Tag("budget-core.AV-09")
    @DisplayName("sem token 401; não membro 404 EVENT_NOT_FOUND")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);

        MvcResult anonymous =
                mvc.perform(get("/api/v1/events/" + eventId + "/budget")).andReturn();
        MvcResult denied = mvc.perform(
                        get("/api/v1/events/" + eventId + "/budget").header("Authorization", "Bearer " + other.token()))
                .andReturn();
        MvcResult deniedPost = createCategory(other, eventId, "{\"name\":\"Intrusa\",\"plannedAmount\":10}");

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(denied).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        assertThat(deniedPost.getResponse().getStatus()).isEqualTo(404);
    }
}
