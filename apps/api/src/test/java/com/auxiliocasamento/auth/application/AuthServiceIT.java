package com.auxiliocasamento.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.auth.dto.LoginRequest;
import com.auxiliocasamento.auth.dto.RegisterRequest;
import com.auxiliocasamento.auth.dto.UserSummaryResponse;
import com.auxiliocasamento.shared.api.ApiException;
import com.auxiliocasamento.shared.api.RateLimitExceededException;
import com.auxiliocasamento.users.api.UserAuthApi;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Fluxo real de autenticação contra o ambiente do Docker Compose
 * (Postgres + Flyway + Redis). Subir antes:
 * {@code docker compose -f infra/compose/docker-compose.yml up -d postgres redis}
 *
 * <p>Sem {@code @Transactional}: cada caso comita de verdade (dados únicos por
 * teste — e-mails e IPs gerados na hora), como em produção.
 */
@SpringBootTest
class AuthServiceIT {

    /** Janela grande só para este contexto: o teste de rate limit não pode
     *  ser atingido por virada de janela de 60s no meio da execução. */
    @DynamicPropertySource
    static void rateLimitWindow(DynamicPropertyRegistry registry) {
        registry.add("app.security.rate-limits.login.window-seconds", () -> 3600);
    }

    private static final String UA = "authservice-it/1.0";

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserAuthApi userAuthApi;

    private static String newEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    private static String newIp() {
        // IP por teste: isola o contador de rate limit no Redis entre os casos
        return "ip-" + UUID.randomUUID();
    }

    @Test
    @Tag("auth-core.AC-02")
    @Tag("auth-core.AV-02")
    @DisplayName("register cria a conta (via evento) e o login em seguida funciona")
    void registerCreatesAccount() {
        String email = newEmail();
        String ip = newIp();

        AuthResponse registered =
                authService.register(new RegisterRequest(email, "Ana Silva", "senha-secreta-1"), ip, UA);

        UUID userId = jwtService.getUserId(registered.accessToken());
        assertThat(registered.user()).isEqualTo(new UserSummaryResponse(userId, "Ana Silva", email));
        assertThat(registered.refreshToken()).hasSize(64);
        assertThat(userAuthApi.findByEmail(email)).isPresent();

        // prova de ponta a ponta: a linha existe com o hash correto
        AuthResponse login = authService.login(new LoginRequest(email, "senha-secreta-1"), ip, UA);
        assertThat(jwtService.getUserId(login.accessToken())).isEqualTo(userId);
    }

    @Test
    @Tag("auth-core.AC-05")
    @Tag("auth-core.AV-07")
    @DisplayName("register duplicado → 409 EMAIL_ALREADY_IN_USE")
    void duplicateRegister() {
        String email = newEmail();
        authService.register(new RegisterRequest(email, "Ana", "senha-secreta-1"), newIp(), UA);

        assertThatThrownBy(
                        () -> authService.register(new RegisterRequest(email, "Outra", "senha-secreta-2"), newIp(), UA))
                .isInstanceOfSatisfying(
                        EmailAlreadyInUseException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_ALREADY_IN_USE"));
    }

    @Test
    @Tag("auth-core.AC-10")
    @Tag("auth-core.AV-17")
    @DisplayName("credenciais inválidas → 401 com a mesma mensagem nos dois casos")
    void invalidCredentials() {
        String email = newEmail();
        String ip = newIp();
        authService.register(new RegisterRequest(email, "Ana", "senha-secreta-1"), ip, UA);

        Throwable wrongPassword =
                catchThrowable(() -> authService.login(new LoginRequest(email, "senha-errada-99"), ip, UA));
        Throwable unknownEmail =
                catchThrowable(() -> authService.login(new LoginRequest(newEmail(), "qualquer-senha"), ip, UA));

        assertThat(wrongPassword).isInstanceOf(InvalidCredentialsException.class);
        assertThat(unknownEmail).isInstanceOf(InvalidCredentialsException.class);
        assertThat(unknownEmail).hasMessage(wrongPassword.getMessage());
    }

    @Test
    @Tag("auth-core.AC-12")
    @Tag("auth-core.AV-21")
    @DisplayName("11ª tentativa de login no minuto → 429 RATE_LIMITED (contagem no Redis)")
    void loginRateLimit() {
        String ip = newIp();
        LoginRequest target = new LoginRequest(newEmail(), "senha1234"); // e-mail inexistente: sem bcrypt

        for (int attempt = 0; attempt < 10; attempt++) {
            assertThatThrownBy(() -> authService.login(target, ip, UA)).isInstanceOf(InvalidCredentialsException.class);
        }
        assertThatThrownBy(() -> authService.login(target, ip, UA))
                .isInstanceOfSatisfying(
                        RateLimitExceededException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("RATE_LIMITED"));
    }

    @Test
    @Tag("auth-core.AC-13")
    @Tag("auth-core.AC-14")
    @Tag("auth-core.AV-24")
    @Tag("auth-inactive-account.AC-05")
    @DisplayName("refresh rotaciona; reutilizar o token antigo → 401")
    void refreshRotatesWithoutReuse() {
        String ip = newIp();
        AuthResponse registered =
                authService.register(new RegisterRequest(newEmail(), "Ana", "senha-secreta-1"), ip, UA);

        AuthResponse refreshed = authService.refresh(registered.refreshToken(), ip, UA);
        assertThat(refreshed.refreshToken()).isNotEqualTo(registered.refreshToken());
        assertThat(jwtService.getUserId(refreshed.accessToken()))
                .isEqualTo(jwtService.getUserId(registered.accessToken()));

        assertThatThrownBy(() -> authService.refresh(registered.refreshToken(), ip, UA))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    @Tag("auth-core.AC-17")
    @Tag("auth-core.AC-18")
    @Tag("auth-core.AV-34")
    @DisplayName("logout revoga o refresh token (e é idempotente)")
    void logoutRevokes() {
        String ip = newIp();
        AuthResponse registered =
                authService.register(new RegisterRequest(newEmail(), "Ana", "senha-secreta-1"), ip, UA);

        authService.logout(registered.refreshToken());
        assertThatThrownBy(() -> authService.refresh(registered.refreshToken(), ip, UA))
                .isInstanceOf(InvalidRefreshTokenException.class);

        authService.logout(registered.refreshToken()); // segunda vez: no-op
    }

    @Test
    @Tag("auth-core.AC-19")
    @Tag("auth-core.AC-21")
    @Tag("auth-core.AV-37")
    @Tag("auth-core.AV-38")
    @DisplayName("/auth/me devolve a identidade; token de usuário inexistente → 401")
    void me() {
        String email = newEmail();
        AuthResponse registered =
                authService.register(new RegisterRequest(email, "Ana Silva", "senha-secreta-1"), newIp(), UA);
        UUID userId = jwtService.getUserId(registered.accessToken());

        assertThat(authService.me(userId)).isEqualTo(new UserSummaryResponse(userId, "Ana Silva", email));

        assertThatThrownBy(() -> authService.me(UUID.randomUUID()))
                .isInstanceOfSatisfying(
                        ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_TOKEN"));
    }
}
