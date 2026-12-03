package com.auxiliocasamento.auth.api;

import com.auxiliocasamento.auth.application.AuthService;
import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.auth.dto.LoginRequest;
import com.auxiliocasamento.auth.dto.RefreshRequest;
import com.auxiliocasamento.auth.dto.RegisterRequest;
import com.auxiliocasamento.auth.dto.UserSummaryResponse;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de autenticação (spec {@code auth.md} §5) — finito: valida o DTO e
 * delega ao {@link AuthService}. O contrato HTTP (status, envelope de erro) é o
 * mesmo de toda a API ({@code shared.md} §2).
 *
 * <p>{@code POST /register}, {@code /login} e {@code /refresh} são públicos no
 * {@code SecurityConfig}; {@code /logout} e {@code /me} exigem Bearer.
 */
@Tag(name = "Auth", description = "Registro, login e gestão de tokens JWT")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Criar conta", description = "Cria a conta e retorna o par de tokens JWT")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Conta criada"),
            @ApiResponse(responseCode = "409", description = "E-mail já cadastrado"),
            @ApiResponse(responseCode = "422", description = "Dados inválidos")
    })
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest httpRequest) {
        AuthResponse response = authService.register(
                request, clientIp(httpRequest), userAgent(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Autenticar", description = "Valida as credenciais e emite o par de tokens")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Autenticado"),
            @ApiResponse(responseCode = "401", description = "Credenciais inválidas (mensagem única)"),
            @ApiResponse(responseCode = "429", description = "Limite de tentativas por IP")
    })
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authService.login(request, clientIp(httpRequest), userAgent(httpRequest));
    }

    @Operation(summary = "Renovar access token",
            description = "Rotaciona o refresh token: o antigo é revogado na hora")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tokens rotacionados"),
            @ApiResponse(responseCode = "401", description = "Token inválido, expirado ou revogado")
    })
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest httpRequest) {
        return authService.refresh(request.refreshToken(), clientIp(httpRequest), userAgent(httpRequest));
    }

    @Operation(summary = "Sair", description = "Revoga o refresh token (idempotente)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Refresh token revogado"),
            @ApiResponse(responseCode = "401", description = "Não autenticado")
    })
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Usuário autenticado", description = "Resumo do usuário do access token corrente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Identidade do usuário"),
            @ApiResponse(responseCode = "401", description = "Token ausente/inválido ou conta excluída")
    })
    @GetMapping("/me")
    public UserSummaryResponse me() {
        return authService.me(AuthenticatedUser.currentUserId());
    }

    /**
     * IP do cliente para o rate limit: primeiro endereço do {@code X-Forwarded-For}
     * (proxy/Caddy na frente), senão {@code X-Real-IP}, senão o remoto.
     */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private static String userAgent(HttpServletRequest request) {
        String userAgent = request.getHeader("User-Agent");
        return userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), 255));
    }
}
