package com.auxiliocasamento.events.api;

import com.auxiliocasamento.events.application.EventDashboardService;
import com.auxiliocasamento.events.dto.DashboardResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard do evento (spec {@code events.md} §4). */
@Tag(name = "Events", description = "Dashboard agregado do evento")
@RestController
@RequestMapping("/api/v1/events")
public class EventDashboardController {

    private final EventDashboardService dashboardService;

    public EventDashboardController(EventDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(
            summary = "Dashboard do evento",
            description = "Convites, orçamento, próximas tarefas e alertas; cache Redis de 60 s")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumo do evento"),
        @ApiResponse(responseCode = "400", description = "id não é UUID (MALFORMED_REQUEST)"),
        @ApiResponse(responseCode = "401", description = "Token ausente ou inválido"),
        @ApiResponse(responseCode = "404", description = "Inexistente ou sem participação (EVENT_NOT_FOUND)")
    })
    @GetMapping("/{eventId}/dashboard")
    public DashboardResponse dashboard(@PathVariable UUID eventId) {
        return dashboardService.get(eventId, AuthenticatedUser.currentUserId());
    }
}
