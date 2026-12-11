package com.auxiliocasamento.guests.api;

import com.auxiliocasamento.guests.application.GuestService;
import com.auxiliocasamento.guests.domain.InviteStatus;
import com.auxiliocasamento.guests.dto.CreateGuestRequest;
import com.auxiliocasamento.guests.dto.GuestResponse;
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
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Convidados de um evento (spec {@code guests.md} §4). */
@Tag(name = "Guests", description = "Lista de convidados por evento")
@RestController
@RequestMapping("/api/v1/events/{eventId}/guests")
public class GuestController {

    private final GuestService guestService;

    public GuestController(GuestService guestService) {
        this.guestService = guestService;
    }

    @Operation(summary = "Listar convidados", description = "Paginado; sort aceita name, createdAt e inviteStatus")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de convidados"),
        @ApiResponse(
                responseCode = "400",
                description = "Parâmetro inválido (MALFORMED_REQUEST ou MAX_PAGE_SIZE_EXCEEDED)"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping
    public PageResponse<GuestResponse> list(
            @PathVariable UUID eventId,
            @Parameter(hidden = true)
                    @PageSort(
                            fields = {"name", "createdAt", "inviteStatus"},
                            defaultSort = "name,asc")
                    PageQuery page,
            @RequestParam(required = false) UUID groupId,
            @RequestParam(required = false) InviteStatus inviteStatus,
            @RequestParam(required = false) Boolean attending,
            @RequestParam(required = false) String search) {
        return guestService.list(
                eventId, AuthenticatedUser.currentUserId(), groupId, inviteStatus, attending, search, page);
    }

    @Operation(summary = "Cadastrar convidado", description = "Só membros do evento")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Convidado criado"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento/grupo não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (VALIDATION_ERROR)")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GuestResponse create(@PathVariable UUID eventId, @Valid @RequestBody CreateGuestRequest request) {
        return guestService.create(eventId, AuthenticatedUser.currentUserId(), request);
    }
}
