package com.auxiliocasamento.events.api;

import com.auxiliocasamento.events.application.EventService;
import com.auxiliocasamento.events.dto.CreateEventRequest;
import com.auxiliocasamento.events.dto.EventResponse;
import com.auxiliocasamento.events.dto.UpdateEventRequest;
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

import java.util.UUID;

/**
 * Eventos (spec {@code events.md} §4) — controller fino: valida e delega ao
 * {@link EventService}; o usuário vem do {@link AuthenticatedUser}.
 */
@Tag(name = "Events", description = "Casamentos/eventos da pessoa autenticada")
@RestController
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @Operation(summary = "Criar evento", description = "A pessoa do token vira titular e membro OWNER")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Evento criado"),
            @ApiResponse(responseCode = "400", description = "JSON malformado (MALFORMED_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "Token ausente/inválido ou conta inexistente"),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (VALIDATION_ERROR)")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(@Valid @RequestBody CreateEventRequest request) {
        return eventService.create(AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Listar eventos", description = "Eventos de que a pessoa é membro, paginados; "
            + "sort aceita title, weddingDate e createdAt (padrão createdAt,desc)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de eventos"),
            @ApiResponse(responseCode = "400", description = "Parâmetro inválido (MALFORMED_REQUEST ou MAX_PAGE_SIZE_EXCEEDED)"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido")
    })
    @GetMapping
    public PageResponse<EventResponse> list(
            @Parameter(hidden = true)
            @PageSort(fields = {"title", "weddingDate", "createdAt"},
                    defaultSort = "createdAt,desc") PageQuery page) {
        return eventService.list(AuthenticatedUser.currentUserId(), page);
    }

    @Operation(summary = "Detalhe do evento", description = "Papel mínimo COLLABORATOR")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Evento"),
            @ApiResponse(responseCode = "400", description = "id não é UUID (MALFORMED_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "403", description = "Papel insuficiente (INSUFFICIENT_ROLE)"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping("/{id}")
    public EventResponse get(@PathVariable UUID id) {
        return eventService.get(id, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Atualizar evento",
            description = "Papel mínimo OWNER; campo ausente preserva, null remove description e weddingDate")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Evento atualizado"),
            @ApiResponse(responseCode = "400", description = "JSON malformado ou id não é UUID (MALFORMED_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "403", description = "Papel insuficiente (INSUFFICIENT_ROLE)"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)"),
            @ApiResponse(responseCode = "422", description = "Dados inválidos (nada é alterado)")
    })
    @PatchMapping("/{id}")
    public EventResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEventRequest request) {
        return eventService.update(id, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Apagar evento", description = "Papel mínimo OWNER; membros saem em cascata")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Evento apagado"),
            @ApiResponse(responseCode = "400", description = "id não é UUID (MALFORMED_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "403", description = "Papel insuficiente (INSUFFICIENT_ROLE)"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        eventService.delete(id, AuthenticatedUser.currentUserId());
    }
}
