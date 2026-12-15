package com.auxiliocasamento.budget.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Limite de dígitos dos valores monetários do orçamento (spec budget.md §5, regra 10): no máximo
 * 10 dígitos inteiros e 2 casas decimais; fora disso, 422 em vez de erro ou arredondamento do banco.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BudgetAmountLimitsIT {

    /** Onze dígitos inteiros e três casas decimais. */
    private static final List<String> OUT_OF_RANGE = List.of("12345678901.00", "10.999");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private ResultActions send(String token, MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String newMemberToken() throws Exception {
        String email = "amount-" + UUID.randomUUID() + "@example.com";
        return json(mvc.perform(post("/api/v1/auth/register")
                                .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email
                                        + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                        .andReturn())
                .get("accessToken")
                .asText();
    }

    private UUID newEvent(String token) throws Exception {
        return UUID.fromString(json(send(token, post("/api/v1/events"), "{\"title\":\"Casamento\"}")
                        .andReturn())
                .get("id")
                .asText());
    }

    private UUID newCategory(String token, UUID eventId) throws Exception {
        return UUID.fromString(json(send(
                                token,
                                post("/api/v1/events/" + eventId + "/budget/categories"),
                                "{\"name\":\"Buffet\",\"plannedAmount\":5000.00}")
                        .andReturn())
                .get("id")
                .asText());
    }

    private static String expense(UUID categoryId, String amount) {
        return "{\"categoryId\":\"" + categoryId + "\",\"description\":\"Sinal\",\"amount\":" + amount
                + ",\"expenseDate\":\"2026-12-01\",\"status\":\"PAID\"}";
    }

    private static void expectInvalid(ResultActions response, String field) throws Exception {
        response.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value(field));
    }

    @Test
    @Tag("input-error-responses.AC-08")
    @Tag("input-error-responses.AV-10")
    @DisplayName("amount com 11 dígitos inteiros ou 3 casas decimais → 422, na criação e na atualização")
    void expenseAmountOutOfRange() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        UUID categoryId = newCategory(token, eventId);
        String expenses = "/api/v1/events/" + eventId + "/expenses";

        for (String amount : OUT_OF_RANGE) {
            expectInvalid(send(token, post(expenses), expense(categoryId, amount)), "amount");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses WHERE event_id = ?", Integer.class, eventId))
                .isZero();

        String expenseId = json(send(token, post(expenses), expense(categoryId, "100.00"))
                        .andExpect(status().isCreated())
                        .andReturn())
                .get("id")
                .asText();
        for (String amount : OUT_OF_RANGE) {
            expectInvalid(send(token, patch(expenses + "/" + expenseId), "{\"amount\":" + amount + "}"), "amount");
        }
        assertThat(jdbc.queryForObject(
                        "SELECT amount FROM expenses WHERE id = ?", BigDecimal.class, UUID.fromString(expenseId)))
                .isEqualByComparingTo("100.00");
    }

    @Test
    @Tag("input-error-responses.AC-08")
    @Tag("input-error-responses.AV-11")
    @DisplayName("plannedAmount com 11 dígitos inteiros ou 3 casas decimais → 422, na criação e na atualização")
    void categoryPlannedAmountOutOfRange() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        String categories = "/api/v1/events/" + eventId + "/budget/categories";

        for (String amount : OUT_OF_RANGE) {
            expectInvalid(
                    send(token, post(categories), "{\"name\":\"Flores\",\"plannedAmount\":" + amount + "}"),
                    "plannedAmount");
        }
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM budget_categories WHERE event_id = ?", Integer.class, eventId))
                .isZero();

        UUID categoryId = newCategory(token, eventId);
        for (String amount : OUT_OF_RANGE) {
            expectInvalid(
                    send(token, patch(categories + "/" + categoryId), "{\"plannedAmount\":" + amount + "}"),
                    "plannedAmount");
        }
        assertThat(jdbc.queryForObject(
                        "SELECT planned_amount FROM budget_categories WHERE id = ?", BigDecimal.class, categoryId))
                .isEqualByComparingTo("5000.00");
    }

    @Test
    @Tag("input-error-responses.AC-08")
    @Tag("input-error-responses.AV-12")
    @DisplayName("o maior valor da coluna, 9999999999.99, é aceito")
    void largestValueIsAccepted() throws Exception {
        String token = newMemberToken();
        UUID eventId = newEvent(token);
        UUID categoryId = newCategory(token, eventId);

        send(token, post("/api/v1/events/" + eventId + "/expenses"), expense(categoryId, "9999999999.99"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(9999999999.99));
    }
}
