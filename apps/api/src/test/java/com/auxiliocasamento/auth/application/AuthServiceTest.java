package com.auxiliocasamento.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.auth.dto.LoginRequest;
import com.auxiliocasamento.auth.dto.RegisterRequest;
import com.auxiliocasamento.auth.dto.UserSummaryResponse;
import com.auxiliocasamento.shared.api.RateLimitExceededException;
import com.auxiliocasamento.shared.infrastructure.RateLimiter;
import com.auxiliocasamento.users.api.UserAuthApi;
import com.auxiliocasamento.users.api.UserCredentials;
import com.auxiliocasamento.users.api.UserRegisteredEvent;
import com.auxiliocasamento.users.api.UserSummary;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Regras do {@link AuthService} (spec {@code auth.md} §10 — casos de erro
 * incluídos). Banco e Redis ficam de fora: dependências mockadas.
 */
class AuthServiceTest {

    private static final String IP = "203.0.113.10";
    private static final String UA = "unit-test/1.0";

    private UserAuthApi userAuthApi;
    private PasswordEncoder passwordEncoder;
    private RefreshTokenService refreshTokenService;
    private ApplicationEventPublisher eventPublisher;
    private RateLimiter rateLimiter;
    private AuthService authService;

    private final JwtService jwtService = new JwtService("unit-test-secret-0123456789abcdef", 15);

    @BeforeEach
    void setUp() {
        userAuthApi = mock(UserAuthApi.class);
        passwordEncoder = new BCryptPasswordEncoder(4); // força baixa só para velocidade do teste
        refreshTokenService = mock(RefreshTokenService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        rateLimiter = mock(RateLimiter.class);
        authService = new AuthService(
                userAuthApi, passwordEncoder, jwtService, refreshTokenService, eventPublisher, rateLimiter);
    }

    // ---------------------------------------------------------------- registro

    @Test
    @Tag("auth-core.AC-03")
    @Tag("auth-core.AC-23")
    @Tag("auth-core.AV-03")
    @DisplayName("register: normaliza e-mail/nome, publica o evento com hash e emite o par de tokens")
    void registerPublishesEventAndTokens() {
        UUID userId = UUID.randomUUID();
        when(userAuthApi.existsByEmail("novo@example.com")).thenReturn(false);
        when(userAuthApi.findByEmail("novo@example.com"))
                .thenReturn(Optional.of(new UserCredentials(userId, "novo@example.com", "Nova", "$2a$4$hash", true)));
        when(refreshTokenService.issue(eq(userId), eq(UA), eq(IP)))
                .thenReturn(new IssuedRefreshToken(
                        "refresh-1", userId, OffsetDateTime.now().plusDays(7)));

        AuthResponse response =
                authService.register(new RegisterRequest("  NOVO@Example.COM ", "  Nova  ", "senha1234"), IP, UA);

        ArgumentCaptor<UserRegisteredEvent> captor = ArgumentCaptor.forClass(UserRegisteredEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        UserRegisteredEvent event = captor.getValue();
        assertThat(event.email()).isEqualTo("novo@example.com");
        assertThat(event.name()).isEqualTo("Nova");
        assertThat(event.passwordHash()).isNotEqualTo("senha1234").startsWith("$2a");

        assertThat(jwtService.getUserId(response.accessToken())).isEqualTo(userId);
        assertThat(response.refreshToken()).isEqualTo("refresh-1");
        assertThat(response.expiresIn()).isEqualTo(900);
        assertThat(response.user()).isEqualTo(new UserSummaryResponse(userId, "Nova", "novo@example.com"));
        verify(rateLimiter).check("register", IP);
    }

    @Test
    @Tag("auth-core.AC-08")
    @Tag("auth-core.AV-13")
    @DisplayName("rate limit de registro estourado → 429 antes de qualquer consulta")
    void registerBlockedByRateLimit() {
        doThrow(new RateLimitExceededException(30)).when(rateLimiter).check("register", IP);

        assertThatThrownBy(() ->
                        authService.register(new RegisterRequest("alvo@example.com", "Nome", "senha1234"), IP, UA))
                .isInstanceOfSatisfying(
                        RateLimitExceededException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("RATE_LIMITED"));

        verifyNoInteractions(userAuthApi, eventPublisher, refreshTokenService);
    }

    @Test
    @Tag("auth-core.AC-05")
    @Tag("auth-core.AV-08")
    @DisplayName("register com e-mail já cadastrado → 409 sem publicar evento")
    void duplicateRegister() {
        when(userAuthApi.existsByEmail("duplicado@example.com")).thenReturn(true);

        assertThatThrownBy(() ->
                        authService.register(new RegisterRequest("duplicado@example.com", "Nome", "senha1234"), IP, UA))
                .isInstanceOfSatisfying(
                        EmailAlreadyInUseException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_ALREADY_IN_USE"));

        verifyNoInteractions(eventPublisher, refreshTokenService);
    }

    @Test
    @Tag("auth-core.AC-05")
    @Tag("auth-core.AV-09")
    @DisplayName("corrida de e-mail único (constraint no listener) → 409, não 500")
    void registerUniqueEmailRace() {
        when(userAuthApi.existsByEmail(anyString())).thenReturn(false);
        doThrow(new DataIntegrityViolationException("users_email_key"))
                .when(eventPublisher)
                .publishEvent(any(Object.class));

        assertThatThrownBy(() ->
                        authService.register(new RegisterRequest("corrida@example.com", "Nome", "senha1234"), IP, UA))
                .isInstanceOf(EmailAlreadyInUseException.class);
    }

    @Test
    @Tag("auth-core.AC-06")
    @Tag("auth-core.AV-10")
    @DisplayName("register sem listener que crie a conta → falha ruidosa (não emite token fantasma)")
    void registerWithoutAccountCreation() {
        when(userAuthApi.existsByEmail(anyString())).thenReturn(false);
        when(userAuthApi.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                        authService.register(new RegisterRequest("fantasma@example.com", "Nome", "senha1234"), IP, UA))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(refreshTokenService);
    }

    // ------------------------------------------------------------------- login

    @Test
    @Tag("auth-core.AC-09")
    @Tag("auth-core.AV-15")
    @DisplayName("login válido → consome a tentativa do rate limit e emite tokens")
    void validLogin() {
        UUID userId = UUID.randomUUID();
        String hash = passwordEncoder.encode("senha-secreta");
        when(userAuthApi.findByEmail("pessoa@example.com"))
                .thenReturn(Optional.of(new UserCredentials(userId, "pessoa@example.com", "Pessoa", hash, true)));
        when(refreshTokenService.issue(eq(userId), eq(UA), eq(IP)))
                .thenReturn(new IssuedRefreshToken(
                        "refresh-2", userId, OffsetDateTime.now().plusDays(7)));

        AuthResponse response = authService.login(new LoginRequest("  PESSOA@Example.com ", "senha-secreta"), IP, UA);

        verify(rateLimiter).check("login", IP);
        assertThat(jwtService.getUserId(response.accessToken())).isEqualTo(userId);
        assertThat(response.refreshToken()).isEqualTo("refresh-2");
    }

    @Test
    @Tag("auth-core.AC-10")
    @Tag("auth-core.AV-18")
    @DisplayName("senha errada e e-mail inexistente → 401 com a MESMA mensagem (sem enumeração)")
    void invalidCredentialsWithoutInformationLeak() {
        UUID userId = UUID.randomUUID();
        when(userAuthApi.findByEmail("pessoa@example.com"))
                .thenReturn(Optional.of(new UserCredentials(
                        userId, "pessoa@example.com", "Pessoa", passwordEncoder.encode("senha-certa"), true)));

        Throwable wrongPassword =
                catchThrowable(() -> authService.login(new LoginRequest("pessoa@example.com", "outra-senha"), IP, UA));
        Throwable unknownEmail =
                catchThrowable(() -> authService.login(new LoginRequest("nao-existe@example.com", "qualquer"), IP, UA));

        assertThat(wrongPassword).isInstanceOf(InvalidCredentialsException.class);
        assertThat(unknownEmail).isInstanceOf(InvalidCredentialsException.class);
        assertThat(unknownEmail).hasMessage(wrongPassword.getMessage());
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    @Tag("auth-core.AC-11")
    @Tag("auth-core.AV-19")
    @Tag("auth-inactive-account.AC-01")
    @DisplayName("conta inativa (SUSPENDED/DELETED) não autentica, mesmo com a senha correta")
    void loginWithInactiveAccount() {
        when(userAuthApi.findByEmail("suspenso@example.com"))
                .thenReturn(Optional.of(new UserCredentials(
                        UUID.randomUUID(),
                        "suspenso@example.com",
                        "Sus",
                        passwordEncoder.encode("senha-certa"),
                        false)));

        assertThatThrownBy(() -> authService.login(new LoginRequest("suspenso@example.com", "senha-certa"), IP, UA))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    @Tag("auth-core.AC-12")
    @Tag("auth-core.AV-22")
    @DisplayName("rate limit estourado → 429 antes de qualquer consulta de credencial")
    void loginBlockedByRateLimit() {
        doThrow(new RateLimitExceededException(30)).when(rateLimiter).check("login", IP);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alvo@example.com", "senha1234"), IP, UA))
                .isInstanceOfSatisfying(
                        RateLimitExceededException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("RATE_LIMITED"));

        verifyNoInteractions(userAuthApi, refreshTokenService);
    }

    // ----------------------------------------------------------------- refresh

    @Test
    @Tag("auth-core.AC-13")
    @Tag("auth-core.AV-25")
    @Tag("auth-inactive-account.AC-05")
    @DisplayName("refresh: rotaciona o token e devolve novo par para o mesmo usuário")
    void refreshRotates() {
        UUID userId = UUID.randomUUID();
        when(refreshTokenService.rotate("antigo", UA, IP))
                .thenReturn(new IssuedRefreshToken(
                        "novo", userId, OffsetDateTime.now().plusDays(7)));
        when(userAuthApi.findById(userId))
                .thenReturn(Optional.of(new UserSummary(userId, "pessoa@example.com", "Pessoa", true)));

        AuthResponse response = authService.refresh("antigo", IP, UA);

        assertThat(response.refreshToken()).isEqualTo("novo");
        assertThat(jwtService.getUserId(response.accessToken())).isEqualTo(userId);
        assertThat(response.user()).isEqualTo(new UserSummaryResponse(userId, "Pessoa", "pessoa@example.com"));
    }

    @Test
    @Tag("auth-core.AC-15")
    @Tag("auth-core.AV-30")
    @DisplayName("refresh com token inválido/revogado → 401 sem consultar o usuário")
    void invalidRefresh() {
        when(refreshTokenService.rotate(anyString(), anyString(), anyString()))
                .thenThrow(new InvalidRefreshTokenException());

        assertThatThrownBy(() -> authService.refresh("lixo", IP, UA))
                .isInstanceOfSatisfying(
                        InvalidRefreshTokenException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));

        verifyNoInteractions(userAuthApi);
    }

    // ------------------------------------------------------- logout e /auth/me

    @Test
    @Tag("auth-core.AC-17")
    @Tag("auth-core.AV-35")
    @DisplayName("logout revoga o refresh token apresentado")
    void logoutRevokes() {
        authService.logout("token-qualquer");
        verify(refreshTokenService).revoke("token-qualquer");
    }

    @Test
    @Tag("auth-core.AC-19")
    @Tag("auth-core.AV-39")
    @Tag("auth-inactive-account.AC-05")
    @DisplayName("/auth/me devolve o resumo do usuário autenticado")
    void meReturnsSummary() {
        UUID userId = UUID.randomUUID();
        when(userAuthApi.findById(userId))
                .thenReturn(Optional.of(new UserSummary(userId, "pessoa@example.com", "Pessoa", true)));

        assertThat(authService.me(userId)).isEqualTo(new UserSummaryResponse(userId, "Pessoa", "pessoa@example.com"));
    }

    @Test
    @Tag("auth-core.AC-21")
    @Tag("auth-core.AV-40")
    @DisplayName("/auth/me com conta já excluída → 401 (o token deixa de valer)")
    void meWithDeletedAccount() {
        assertThatThrownBy(() -> authService.me(UUID.randomUUID())).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    @Tag("auth-inactive-account.AC-02")
    @DisplayName("refresh de conta inativa → 401 INVALID_REFRESH_TOKEN, sem novo par de tokens")
    void refreshWithInactiveAccount() {
        UUID userId = UUID.randomUUID();
        when(refreshTokenService.rotate("antigo", UA, IP))
                .thenReturn(new IssuedRefreshToken(
                        "novo", userId, OffsetDateTime.now().plusDays(7)));
        when(userAuthApi.findById(userId))
                .thenReturn(Optional.of(new UserSummary(userId, "pessoa@example.com", "Pessoa", false)));

        assertThatThrownBy(() -> authService.refresh("antigo", IP, UA))
                .isInstanceOfSatisfying(
                        InvalidRefreshTokenException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @Tag("auth-inactive-account.AC-03")
    @DisplayName("/auth/me de conta inativa → 401 INVALID_TOKEN")
    void meWithInactiveAccount() {
        UUID userId = UUID.randomUUID();
        when(userAuthApi.findById(userId))
                .thenReturn(Optional.of(new UserSummary(userId, "pessoa@example.com", "Pessoa", false)));

        assertThatThrownBy(() -> authService.me(userId))
                .isInstanceOfSatisfying(
                        InvalidTokenException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_TOKEN"));
    }
}
