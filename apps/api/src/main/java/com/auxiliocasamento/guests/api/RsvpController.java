package com.auxiliocasamento.guests.api;

import com.auxiliocasamento.guests.application.RsvpService;
import com.auxiliocasamento.guests.dto.RsvpPreviewResponse;
import com.auxiliocasamento.guests.dto.RsvpResponse;
import com.auxiliocasamento.guests.dto.RsvpSubmitRequest;
import com.auxiliocasamento.shared.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** RSVP público por token opaco (spec {@code guests.md} §4 e §5). */
@Tag(name = "Rsvp", description = "Confirmação pública de presença por link tokenizado")
@RestController
@RequestMapping("/api/v1/rsvp")
public class RsvpController {

    private final RsvpService rsvpService;

    private final ClientIpResolver clientIpResolver;

    public RsvpController(RsvpService rsvpService, ClientIpResolver clientIpResolver) {
        this.rsvpService = rsvpService;
        this.clientIpResolver = clientIpResolver;
    }

    @Operation(summary = "Prévia do convite", description = "Público; muda o status de SENT para VIEWED")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Dados para o formulário"),
        @ApiResponse(responseCode = "401", description = "Token inválido ou vencido (INVALID_RSVP_TOKEN)")
    })
    @GetMapping("/{token}")
    public RsvpPreviewResponse preview(@PathVariable String token) {
        return rsvpService.preview(token);
    }

    @Operation(summary = "Submeter RSVP", description = "Público; upsert com limite de 5 requisições por minuto por IP")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resposta registrada"),
        @ApiResponse(responseCode = "400", description = "JSON malformado (MALFORMED_REQUEST)"),
        @ApiResponse(responseCode = "401", description = "Token inválido ou vencido (INVALID_RSVP_TOKEN)"),
        @ApiResponse(responseCode = "422", description = "Acompanhantes excedidos ou DTO inválido"),
        @ApiResponse(responseCode = "429", description = "Limite por IP excedido (RATE_LIMITED)")
    })
    @PostMapping("/{token}")
    public RsvpResponse submit(
            @PathVariable String token, @Valid @RequestBody RsvpSubmitRequest request, HttpServletRequest httpRequest) {
        return rsvpService.submit(token, request, clientIpResolver.resolve(httpRequest));
    }
}
