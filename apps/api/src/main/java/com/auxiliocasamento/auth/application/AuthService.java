package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.auth.dto.LoginRequest;
import com.auxiliocasamento.auth.dto.RegisterRequest;
import com.auxiliocasamento.auth.dto.UserSummaryResponse;
import com.auxiliocasamento.auth.infrastructure.RateLimiter;
import com.auxiliocasamento.users.api.UserAuthApi;
import com.auxiliocasamento.users.api.UserCredentials;
import com.auxiliocasamento.users.api.UserRegisteredEvent;
import com.auxiliocasamento.users.api.UserSummary;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Casos de uso de autenticação (spec {@code auth.md} §5/§6): registro, login,
 * refresh com rotação, logout e perfil do autenticado.
 *
 * <p><strong>Registro por evento</strong>: o {@code auth} valida, faz o hash da
 * senha e publica {@link UserRegisteredEvent}; o {@code users} cria a linha na
 * mesma transação (listener síncrono) e o {@code auth} relê o id para emitir os
 * tokens. A leitura de credenciais/identidade passa pela API pública
 * {@link UserAuthApi} — o módulo {@code auth} nunca toca em
 * {@code users/domain} (ver spec {@code auth.md} §11).
 *
 * <p><strong>Rate limit de endpoints públicos</strong>: registro (5/min) e
 * login (10/min) por IP, verificados <em>antes</em> de qualquer trabalho
 * ({@link RateLimiter}).
 */
@Service
public class AuthService {

    private final UserAuthApi userAuthApi;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final ApplicationEventPublisher eventPublisher;
    private final RateLimiter rateLimiter;

    public AuthService(
            UserAuthApi userAuthApi,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            ApplicationEventPublisher eventPublisher,
            RateLimiter rateLimiter) {
        this.userAuthApi = userAuthApi;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.eventPublisher = eventPublisher;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Cria a conta e emite o par de tokens (spec §5 /register).
     *
     * @throws RateLimitExceededException limite de registros por IP estourado (429)
     * @throws EmailAlreadyInUseException e-mail já cadastrado (409) — inclusive na
     *                                    corrida entre dois registros simultâneos
     */
    @Transactional
    public AuthResponse register(RegisterRequest request, String ip, String userAgent) {
        rateLimiter.check("register", ip);
        String email = normalize(request.email());
        if (userAuthApi.existsByEmail(email)) {
            throw new EmailAlreadyInUseException();
        }
        String passwordHash = passwordEncoder.encode(request.password());
        try {
            eventPublisher.publishEvent(new UserRegisteredEvent(
                    email, request.name().trim(), passwordHash));
        } catch (DataIntegrityViolationException e) {
            // corrida de e-mail único: a constraint UNIQUE disparou no listener
            throw new EmailAlreadyInUseException();
        }
        UserCredentials created = userAuthApi.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException(
                        "Usuário recém-registrado não encontrado após o evento"));
        return issueTokens(created.id(), toSummary(created), ip, userAgent);
    }

    /**
     * Autentica e emite o par de tokens (spec §5 /login).
     *
     * @throws RateLimitExceededException limite por IP estourado (429)
     * @throws InvalidCredentialsException      e-mail inexistente, senha errada ou conta inativa (401)
     */
    public AuthResponse login(LoginRequest request, String ip, String userAgent) {
        rateLimiter.check("login", ip);
        UserCredentials credentials = userAuthApi.findByEmail(normalize(request.email()))
                .orElseThrow(InvalidCredentialsException::new);
        if (!credentials.active()
                || !passwordEncoder.matches(request.password(), credentials.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return issueTokens(credentials.id(), toSummary(credentials), ip, userAgent);
    }

    /**
     * Rotaciona o refresh token e devolve um novo par (spec §5 /refresh).
     * O token antigo é revogado — reutilizá-lo depois disso falha (401).
     */
    @Transactional
    public AuthResponse refresh(String refreshToken, String ip, String userAgent) {
        IssuedRefreshToken rotated = refreshTokenService.rotate(refreshToken, userAgent, ip);
        UserSummary user = userAuthApi.findById(rotated.userId())
                .orElseThrow(InvalidRefreshTokenException::new);
        return new AuthResponse(
                jwtService.generateAccessToken(rotated.userId()),
                rotated.token(),
                jwtService.getExpiresInSeconds(),
                new UserSummaryResponse(user.id(), user.name(), user.email()));
    }

    /** Revoga o refresh token (spec §5 /logout). Idempotente. */
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    /**
     * Identidade do usuário autenticado (spec §5 /auth/me).
     *
     * @throws InvalidTokenException se a conta não existir mais (ex.: excluída) —
     *                               o token deixa de valer, 401
     */
    public UserSummaryResponse me(UUID userId) {
        return userAuthApi.findById(userId)
                .map(user -> new UserSummaryResponse(user.id(), user.name(), user.email()))
                .orElseThrow(() -> new InvalidTokenException("Access token inválido ou expirado"));
    }

    private AuthResponse issueTokens(UUID userId, UserSummaryResponse user, String ip, String userAgent) {
        String accessToken = jwtService.generateAccessToken(userId);
        IssuedRefreshToken refresh = refreshTokenService.issue(userId, userAgent, ip);
        return new AuthResponse(accessToken, refresh.token(), jwtService.getExpiresInSeconds(), user);
    }

    private static UserSummaryResponse toSummary(UserCredentials credentials) {
        return new UserSummaryResponse(credentials.id(), credentials.name(), credentials.email());
    }

    /** E-mail sempre minúsculo e sem espaços — mesma regra para registro e login. */
    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
