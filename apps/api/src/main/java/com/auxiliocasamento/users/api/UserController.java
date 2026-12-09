package com.auxiliocasamento.users.api;

import com.auxiliocasamento.shared.security.AuthenticatedUser;
import com.auxiliocasamento.users.application.UserService;
import com.auxiliocasamento.users.dto.DeleteAccountRequest;
import com.auxiliocasamento.users.dto.UpdateProfileRequest;
import com.auxiliocasamento.users.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Perfil da própria conta (spec {@code users.md} §4) — controller fino:
 * valida o DTO e delega ao {@link UserService}; o usuário vem do principal do
 * {@code shared} ({@code shared.md} §13, ADR-007), sem aceitar identificador
 * na rota.
 *
 * <p>{@code DELETE /users/me} e {@code GET /users/:id} ficam para as features
 * de exclusão de conta e perfil de terceiros.
 */
@Tag(name = "Users", description = "Perfil do usuário autenticado")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Perfil próprio", description = "Dados da conta identificada pelo access token")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Perfil do usuário"),
        @ApiResponse(responseCode = "401", description = "Token ausente/inválido ou conta inexistente")
    })
    @GetMapping("/me")
    public UserResponse me() {
        return userService.getProfile(AuthenticatedUser.currentUserId());
    }

    @Operation(
            summary = "Atualizar perfil próprio",
            description = "Altera somente name e avatarUrl; campo ausente preserva o valor atual")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Perfil atualizado"),
        @ApiResponse(responseCode = "400", description = "JSON malformado"),
        @ApiResponse(responseCode = "401", description = "Token ausente/inválido ou conta inexistente"),
        @ApiResponse(responseCode = "422", description = "Dados inválidos (nenhum campo alterado)")
    })
    @PatchMapping("/me")
    public UserResponse patchMe(@Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(AuthenticatedUser.currentUserId(), request);
    }

    @Operation(
            summary = "Excluir conta própria",
            description =
                    "Remove de fato a conta do token; exige a senha e falha enquanto a pessoa for titular de um evento")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Conta removida"),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente/inválido, conta inexistente ou senha incorreta"),
        @ApiResponse(responseCode = "409", description = "Titular de evento existente (ACCOUNT_OWNS_EVENTS)"),
        @ApiResponse(responseCode = "422", description = "Senha ausente ou em branco")
    })
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteAccount(AuthenticatedUser.currentUserId(), request);
    }
}
