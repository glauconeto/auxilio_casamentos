package com.auxiliocasamento.budget.api;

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

/** Contrato HTTP de despesas (spec budget.md §3, §4 e §5). */
@SpringBootTest
@AutoConfigureMockMvc
class ExpenseControllerIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private record Person(UUID id, String token) {}

    private Person newPerson() throws Exception {
        String email = "expense-" + UUID.randomUUID() + "@example.com";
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

    private UUID newCategory(Person person, UUID eventId, String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/events/" + eventId + "/budget/categories")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"plannedAmount\":5000}"))
                .andReturn();
        return UUID.fromString(json(result).get("id").asText());
    }

    private UUID newVendor(UUID eventId) {
        return jdbc.queryForObject(
                "INSERT INTO vendors (event_id, name, category) VALUES (?, 'Buffet Bem-Te-Vi', 'BUFFET') RETURNING id",
                UUID.class,
                eventId);
    }

    private MvcResult createExpense(Person person, UUID eventId, String body) throws Exception {
        return mvc.perform(post("/api/v1/events/" + eventId + "/expenses")
                        .header("Authorization", "Bearer " + person.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @Tag("budget-core.AC-06")
    @Tag("budget-core.AV-05")
    @DisplayName("criar despesa com categoria e fornecedor válidos; recusar os inválidos")
    void create() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID categoryId = newCategory(person, eventId, "Recepção");
        UUID vendorId = newVendor(eventId);

        MvcResult created = createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + categoryId + "\",\"vendorId\":\"" + vendorId
                        + "\",\"description\":\"Degustação\",\"amount\":1500.50,\"expenseDate\":\"2026-11-01\",\"status\":\"PAID\"}");
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        assertThat(json(created).get("categoryName").asText()).isEqualTo("Recepção");
        assertThat(json(created).get("vendorName").asText()).isEqualTo("Buffet Bem-Te-Vi");
        assertThat(json(created).get("status").asText()).isEqualTo("PAID");

        MvcResult unknownCategory = createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + UUID.randomUUID()
                        + "\",\"description\":\"X\",\"amount\":10,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}");
        MvcResult zeroAmount = createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + categoryId
                        + "\",\"description\":\"X\",\"amount\":0,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}");
        MvcResult unknownVendor = createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + categoryId + "\",\"vendorId\":\"" + UUID.randomUUID()
                        + "\",\"description\":\"X\",\"amount\":10,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}");
        MvcResult derivedStatus = createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + categoryId
                        + "\",\"description\":\"X\",\"amount\":10,\"expenseDate\":\"2026-11-01\",\"status\":\"OVERDUE\"}");

        assertThat(unknownCategory.getResponse().getStatus()).isEqualTo(404);
        assertThat(zeroAmount.getResponse().getStatus()).isEqualTo(422);
        assertThat(unknownVendor.getResponse().getStatus()).isEqualTo(422);
        assertThat(json(unknownVendor).get("error").get("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(derivedStatus.getResponse().getStatus()).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses WHERE event_id = ?", Integer.class, eventId))
                .isEqualTo(1);
    }

    @Test
    @Tag("budget-core.AC-07")
    @Tag("budget-core.AV-06")
    @DisplayName("listagem paginada com filtros e rejeita sort fora da lista")
    void list() throws Exception {
        Person person = newPerson();
        UUID eventId = newEvent(person);
        UUID category = newCategory(person, eventId, "Recepção");
        UUID other = newCategory(person, eventId, "Vestuário");
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + category
                        + "\",\"description\":\"Buffet\",\"amount\":3000,\"expenseDate\":\"2026-10-01\",\"status\":\"PAID\"}");
        createExpense(
                person,
                eventId,
                "{\"categoryId\":\"" + other
                        + "\",\"description\":\"Vestido\",\"amount\":2000,\"expenseDate\":\"2026-11-15\",\"status\":\"PENDING\"}");

        MvcResult filtered = mvc.perform(
                        get("/api/v1/events/" + eventId + "/expenses?categoryId=" + other + "&sort=amount,desc")
                                .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(filtered.getResponse().getStatus()).isEqualTo(200);
        JsonNode data = json(filtered).get("data");
        assertThat(data.size()).isEqualTo(1);
        assertThat(data.get(0).get("description").asText()).isEqualTo("Vestido");
        assertThat(json(filtered).get("meta").get("total").asInt()).isEqualTo(1);

        MvcResult byDate = mvc.perform(get("/api/v1/events/" + eventId + "/expenses?from=2026-11-01&to=2026-11-30")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(json(byDate).get("data").size()).isEqualTo(1);

        MvcResult badSort = mvc.perform(get("/api/v1/events/" + eventId + "/expenses?sort=description,asc")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(badSort.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(badSort).get("error").get("code").asText()).isEqualTo("MALFORMED_REQUEST");

        MvcResult tooBig = mvc.perform(get("/api/v1/events/" + eventId + "/expenses?size=101")
                        .header("Authorization", "Bearer " + person.token()))
                .andReturn();
        assertThat(tooBig.getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    @Tag("budget-core.AC-08")
    @Tag("budget-core.AV-07")
    @DisplayName("despesa vencida volta como OVERDUE sem alterar o banco; de outro evento é 404")
    void overdueIsComputed() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID category = newCategory(owner, eventId, "Música");
        UUID expenseId = UUID.fromString(json(createExpense(
                        owner,
                        eventId,
                        "{\"categoryId\":\"" + category
                                + "\",\"description\":\"DJ\",\"amount\":800,\"expenseDate\":\"2026-01-05\",\"dueDate\":\"2026-02-01\",\"status\":\"PENDING\"}"))
                .get("id")
                .asText());

        MvcResult detail = mvc.perform(get("/api/v1/events/" + eventId + "/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();
        MvcResult foreign = mvc.perform(get("/api/v1/events/" + newEvent(other) + "/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + other.token()))
                .andReturn();

        assertThat(detail.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(detail).get("status").asText()).isEqualTo("OVERDUE");
        assertThat(jdbc.queryForObject("SELECT status FROM expenses WHERE id = ?", String.class, expenseId))
                .isEqualTo("PENDING");
        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    @Tag("budget-core.AC-09")
    @Tag("budget-core.AV-08")
    @DisplayName("atualizar e excluir despesa")
    void updateAndDelete() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID category = newCategory(owner, eventId, "Flores");
        UUID expenseId = UUID.fromString(json(createExpense(
                        owner,
                        eventId,
                        "{\"categoryId\":\"" + category
                                + "\",\"description\":\"Decoração\",\"amount\":500,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}"))
                .get("id")
                .asText());

        MvcResult patched = mvc.perform(patch("/api/v1/events/" + eventId + "/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAID\",\"amount\":600}"))
                .andReturn();
        MvcResult denied = mvc.perform(delete("/api/v1/events/" + newEvent(other) + "/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + other.token()))
                .andReturn();
        MvcResult removed = mvc.perform(delete("/api/v1/events/" + eventId + "/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();

        assertThat(patched.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(patched).get("status").asText()).isEqualTo("PAID");
        assertThat(json(patched).get("amount").decimalValue()).isEqualByComparingTo("600");
        assertThat(denied.getResponse().getStatus()).isEqualTo(404);
        assertThat(removed.getResponse().getStatus()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses WHERE id = ?", Integer.class, expenseId))
                .isZero();
    }

    @Test
    @Tag("budget-core.AC-10")
    @Tag("budget-core.AV-09")
    @DisplayName("rotas de despesa: 401 sem token e 404 para não membro")
    void authorization() throws Exception {
        Person owner = newPerson();
        Person other = newPerson();
        UUID eventId = newEvent(owner);
        UUID category = newCategory(owner, eventId, "Outros");

        MvcResult anonymous =
                mvc.perform(get("/api/v1/events/" + eventId + "/expenses")).andReturn();
        MvcResult deniedList = mvc.perform(get("/api/v1/events/" + eventId + "/expenses")
                        .header("Authorization", "Bearer " + other.token()))
                .andReturn();
        MvcResult deniedCreate = createExpense(
                other,
                eventId,
                "{\"categoryId\":\"" + category
                        + "\",\"description\":\"X\",\"amount\":10,\"expenseDate\":\"2026-11-01\",\"status\":\"PENDING\"}");

        assertThat(anonymous.getResponse().getStatus()).isEqualTo(401);
        assertThat(deniedList.getResponse().getStatus()).isEqualTo(404);
        assertThat(json(deniedList).get("error").get("code").asText()).isEqualTo("EVENT_NOT_FOUND");
        assertThat(deniedCreate.getResponse().getStatus()).isEqualTo(404);
    }
}
