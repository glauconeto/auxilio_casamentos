package com.auxiliocasamento.guests.api;

import com.auxiliocasamento.guests.application.GuestGroupService;
import com.auxiliocasamento.guests.dto.GuestGroupRequest;
import com.auxiliocasamento.guests.dto.GuestGroupResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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

/** Grupos/famílias de convidados (spec {@code guests.md} §4). */
@Tag(name = "GuestGroups", description = "Grupos de convidados por evento")
@RestController
@RequestMapping("/api/v1/events/{eventId}/guest-groups")
public class GuestGroupController {

    private final GuestGroupService groupService;

    public GuestGroupController(GuestGroupService groupService) {
        this.groupService = groupService;
    }

    @Operation(summary = "Listar grupos", description = "Array ordenado por nome")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Grupos do evento"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Evento inexistente ou sem participação")
    })
    @GetMapping
    public List<GuestGroupResponse> list(@PathVariable UUID eventId) {
        return groupService.list(eventId, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Criar grupo", description = "Só membros do evento")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Grupo criado"),
        @ApiResponse(responseCode = "422", description = "Nome inválido (VALIDATION_ERROR)")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GuestGroupResponse create(@PathVariable UUID eventId, @Valid @RequestBody GuestGroupRequest request) {
        return groupService.create(eventId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Renomear grupo")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Grupo atualizado"),
        @ApiResponse(responseCode = "404", description = "Grupo/evento não encontrado ou sem participação"),
        @ApiResponse(responseCode = "422", description = "Nome inválido (VALIDATION_ERROR)")
    })
    @PatchMapping("/{groupId}")
    public GuestGroupResponse rename(
            @PathVariable UUID eventId, @PathVariable UUID groupId, @Valid @RequestBody GuestGroupRequest request) {
        return groupService.rename(eventId, groupId, AuthenticatedUser.currentUserId(), request);
    }

    @Operation(summary = "Remover grupo", description = "Os convidados ficam sem grupo")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Grupo removido"),
        @ApiResponse(responseCode = "404", description = "Grupo/evento não encontrado ou sem participação")
    })
    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID eventId, @PathVariable UUID groupId) {
        groupService.delete(eventId, groupId, AuthenticatedUser.currentUserId());
    }
}
