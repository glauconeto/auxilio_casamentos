package com.auxiliocasamento.budget.api;

import com.auxiliocasamento.budget.application.BudgetService;
import com.auxiliocasamento.budget.dto.BudgetCategoryResponse;
import com.auxiliocasamento.budget.dto.BudgetSummaryResponse;
import com.auxiliocasamento.budget.dto.CreateBudgetCategoryRequest;
import com.auxiliocasamento.budget.dto.UpdateBudgetCategoryRequest;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Resumo e categorias do orçamento (spec {@code budget.md} §4). */
@Tag(name = "Budget", description = "Orçamento do evento: categorias e planejado vs. realizado")
@RestController
@RequestMapping("/api/v1/events/{eventId}/budget")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @Operation(summary = "Resumo do orçamento", description = "Totais, categorias e despesas a vencer em 7 dias")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumo do evento"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping
    public BudgetSummaryResponse summary(@PathVariable UUID eventId) {
        return budgetService.summary(eventId, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Criar categoria de gasto")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Categoria criada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (VALIDATION_ERROR)")
    })
    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetCategoryResponse create(
            @PathVariable UUID eventId, @Valid @RequestBody CreateBudgetCategoryRequest request) {
        return budgetService.create(eventId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Atualizar categoria", description = "Campo ausente ou nulo preserva o valor atual")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Categoria atualizada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Categoria/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (nada é alterado)")
    })
    @PatchMapping("/categories/{categoryId}")
    public BudgetCategoryResponse update(
            @PathVariable UUID eventId,
            @PathVariable UUID categoryId,
            @Valid @RequestBody UpdateBudgetCategoryRequest request) {
        return budgetService.update(eventId, categoryId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Remover categoria", description = "Recusada quando há despesas vinculadas")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Categoria removida"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Categoria/evento não encontrado ou sem participação"),
        @ApiResponse(
                responseCode = "409",
                description = "Categoria com despesas vinculadas (BUDGET_CATEGORY_HAS_EXPENSES)")
    })
    @DeleteMapping("/categories/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID eventId, @PathVariable UUID categoryId) {
        budgetService.delete(eventId, categoryId, AuthenticatedUser.currentUserId());
    }
}
