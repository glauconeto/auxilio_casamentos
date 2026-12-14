package com.auxiliocasamento.guests.api;

import com.auxiliocasamento.guests.application.GuestService;
import com.auxiliocasamento.guests.application.RsvpService;
import com.auxiliocasamento.guests.dto.GuestInviteResponse;
import com.auxiliocasamento.guests.dto.GuestResponse;
import com.auxiliocasamento.guests.dto.UpdateGuestRequest;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Atualização e remoção de convidado (spec {@code guests.md} §4). */
@Tag(name = "Guests", description = "Atualização e remoção de convidados")
@RestController
@RequestMapping("/api/v1/guests")
public class GuestManagementController {

    private final GuestService guestService;
    private final RsvpService rsvpService;

    public GuestManagementController(GuestService guestService, RsvpService rsvpService) {
        this.guestService = guestService;
        this.rsvpService = rsvpService;
    }

    @Operation(
            summary = "Gerar link de RSVP",
            description = "Só membros; token de 32 bytes em hex, válido até a data do casamento + 7 dias")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Token e validade gerados"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Convidado/evento não encontrado ou sem participação")
    })
    @PostMapping("/{guestId}/invite")
    public GuestInviteResponse invite(@PathVariable UUID guestId) {
        return rsvpService.issue(guestId, AuthenticatedUser.currentUserId());
    }

    @Operation(
            summary = "Atualizar convidado",
            description = "Atualização parcial: campo ausente ou nulo preserva o valor atual")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Convidado atualizado"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Convidado/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (nada é alterado)")
    })
    @PatchMapping("/{guestId}")
    public GuestResponse update(@PathVariable UUID guestId, @Valid @RequestBody UpdateGuestRequest request) {
        return guestService.update(guestId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Remover convidado", description = "A resposta de RSVP é apagada em cascata")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Convidado removido"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Convidado/evento não encontrado ou sem participação")
    })
    @DeleteMapping("/{guestId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID guestId) {
        guestService.delete(guestId, AuthenticatedUser.currentUserId());
    }
}
