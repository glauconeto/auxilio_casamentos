package com.auxiliocasamento.budget.api;

import com.auxiliocasamento.budget.application.ExpenseService;
import com.auxiliocasamento.budget.domain.ExpenseStatus;
import com.auxiliocasamento.budget.dto.CreateExpenseRequest;
import com.auxiliocasamento.budget.dto.ExpenseResponse;
import com.auxiliocasamento.budget.dto.UpdateExpenseRequest;
import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.api.PageSort;
import com.auxiliocasamento.shared.dto.PageResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Despesas do evento (spec {@code budget.md} §4). */
@Tag(name = "Expenses", description = "Despesas do orçamento com status calculado")
@RestController
@RequestMapping("/api/v1/events/{eventId}/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @Operation(summary = "Listar despesas", description = "Paginado; sort aceita expenseDate e amount")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de despesas"),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetro inválido (MALFORMED_REQUEST ou MAX_PAGE_SIZE_EXCEEDED)"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping
    public PageResponse<ExpenseResponse> list(
            @PathVariable UUID eventId,
            @Parameter(hidden = true)
                    @PageSort(
                            fields = {"expenseDate", "amount"},
                            defaultSort = "expenseDate,desc")
                    PageQuery page,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) ExpenseStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return expenseService.list(eventId, AuthenticatedUser.currentUserId(), categoryId, status, from, to, page);
    }

    @Operation(summary = "Registrar despesa")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Despesa criada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Categoria/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos, fornecedor inválido ou status derivado")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseResponse create(@PathVariable UUID eventId, @Valid @RequestBody CreateExpenseRequest request) {
        return expenseService.create(eventId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Detalhe da despesa", description = "Vencida é devolvida com status OVERDUE")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Despesa"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Despesa/evento não encontrado ou sem participação")
    })
    @GetMapping("/{expenseId}")
    public ExpenseResponse get(@PathVariable UUID eventId, @PathVariable UUID expenseId) {
        return expenseService.get(eventId, expenseId, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Atualizar despesa", description = "Campo ausente ou nulo preserva o valor atual")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Despesa atualizada"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Despesa/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (nada é alterado)")
    })
    @PatchMapping("/{expenseId}")
    public ExpenseResponse update(
            @PathVariable UUID eventId,
            @PathVariable UUID expenseId,
            @Valid @RequestBody UpdateExpenseRequest request) {
        return expenseService.update(eventId, expenseId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Remover despesa")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Despesa removida"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Despesa/evento não encontrado ou sem participação")
    })
    @DeleteMapping("/{expenseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID eventId, @PathVariable UUID expenseId) {
        expenseService.delete(eventId, expenseId, AuthenticatedUser.currentUserId());
    }
}
