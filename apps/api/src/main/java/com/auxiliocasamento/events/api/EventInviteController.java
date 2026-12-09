package com.auxiliocasamento.events.api;

import com.auxiliocasamento.events.application.EventInviteService;
import com.auxiliocasamento.events.dto.EventInviteResponse;
import com.auxiliocasamento.events.dto.EventResponse;
import com.auxiliocasamento.events.dto.InvitePreviewResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Convite por link (spec {@code events.md} §4) — controller fino; todas as rotas exigem login. */
@Tag(name = "Event invites", description = "Convite do(a) parceiro(a) por link")
@RestController
@RequestMapping("/api/v1")
public class EventInviteController {

    private final EventInviteService inviteService;

    public EventInviteController(EventInviteService inviteService) {
        this.inviteService = inviteService;
    }

    @Operation(summary = "Gerar convite", description = "Substitui o convite pendente; o token só aparece nesta resposta")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Convite gerado"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "Evento com dois membros (EVENT_FULL)")
    })
    @PostMapping("/events/{id}/invites")
    @ResponseStatus(HttpStatus.CREATED)
    public EventInviteResponse create(@PathVariable UUID id) {
        return inviteService.create(id, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Revogar convite pendente")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sem convite pendente"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @DeleteMapping("/events/{id}/invites")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id) {
        inviteService.revoke(id, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Prévia do convite", description = "Título, data e quem convidou; não altera nada")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Prévia"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Convite inválido (INVITE_NOT_FOUND)")
    })
    @GetMapping("/invites/{token}")
    public InvitePreviewResponse preview(@PathVariable String token) {
        return inviteService.preview(token);
    }

    @Operation(summary = "Aceitar convite", description = "A pessoa vira membro do evento; o convite é consumido")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Evento"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Convite inválido (INVITE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "Já é membro (ALREADY_MEMBER) ou evento cheio (EVENT_FULL)")
    })
    @PostMapping("/invites/{token}/accept")
    public EventResponse accept(@PathVariable String token) {
        return inviteService.accept(token, AuthenticatedUser.currentUserId());
    }
}
