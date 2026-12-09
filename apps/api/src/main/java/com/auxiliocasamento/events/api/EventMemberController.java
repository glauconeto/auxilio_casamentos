package com.auxiliocasamento.events.api;

import com.auxiliocasamento.events.application.EventMemberService;
import com.auxiliocasamento.events.dto.EventMemberResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Membros do evento (spec {@code events.md} §4) — controller fino. */
@Tag(name = "Event members", description = "O casal como membros do evento")
@RestController
@RequestMapping("/api/v1/events/{id}/members")
public class EventMemberController {

    private final EventMemberService memberService;

    public EventMemberController(EventMemberService memberService) {
        this.memberService = memberService;
    }

    @Operation(summary = "Listar membros", description = "Em ordem de entrada; sem e-mail")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Membros"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping
    public List<EventMemberResponse> list(@PathVariable UUID id) {
        return memberService.list(id, AuthenticatedUser.currentUserId());
    }

    @Operation(summary = "Sair do evento", description = "O titular que sai passa a titularidade ao outro membro")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Participação removida"),
            @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
            @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "Membro único (LAST_MEMBER)")
    })
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable UUID id) {
        memberService.leave(id, AuthenticatedUser.currentUserId());
    }
}
