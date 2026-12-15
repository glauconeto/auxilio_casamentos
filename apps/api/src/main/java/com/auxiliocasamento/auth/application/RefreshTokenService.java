package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.auth.domain.RefreshToken;
import com.auxiliocasamento.auth.domain.RefreshTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emissão, rotação e revogação dos refresh tokens opacos (TTL 7 dias).
 *
 * <p>Regras (spec {@code auth.md} §6 / ADR-005):
 * <ul>
 *   <li>token = 32 bytes de {@link SecureRandom} em hex (64 caracteres);</li>
 *   <li>só o SHA-256 hex é persistido — a tabela nunca guarda o valor puro;</li>
 *   <li>a cada rotação o token antigo é revogado e um novo par é emitido;</li>
 *   <li>token revogado/expirado → {@link InvalidRefreshTokenException} (mensagem única, sem detalhar).</li>
 * </ul>
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final Duration refreshTtl;

    public RefreshTokenService(
            RefreshTokenRepository repository, @Value("${app.jwt.refresh-ttl-days}") long refreshTtlDays) {
        this.repository = repository;
        this.refreshTtl = Duration.ofDays(refreshTtlDays);
    }

    /** Emite um novo refresh token para o usuário. */
    @Transactional
    public IssuedRefreshToken issue(UUID userId, String userAgent, String ip) {
        String token = generateToken();
        RefreshToken entity = RefreshToken.issue(
                userId, sha256Hex(token), OffsetDateTime.now().plus(refreshTtl), userAgent, ip);
        repository.save(entity);
        return new IssuedRefreshToken(token, entity.getUserId(), entity.getExpiresAt());
    }

    /**
     * Valida o token apresentado, revoga-o e emite um novo (rotação obrigatória).
     *
     * <p>A revogação é condicional no banco: de várias rotações simultâneas do mesmo token, só a
     * que de fato o revogou emite o sucessor; as demais são recusadas como reúso.
     *
     * @throws InvalidRefreshTokenException se o token for desconhecido, expirado ou já revogado
     */
    @Transactional
    public IssuedRefreshToken rotate(String token, String userAgent, String ip) {
        RefreshToken current = findValid(token);
        UUID userId = current.getUserId();
        if (repository.revokeIfActive(current.getId(), OffsetDateTime.now()) == 0) {
            throw new InvalidRefreshTokenException();
        }
        return issue(userId, userAgent, ip);
    }

    /**
     * Revoga o token apresentado (logout). Idempotente: desconhecido ou já revogado = no-op.
     */
    @Transactional
    public void revoke(String token) {
        repository.findByTokenHash(sha256Hex(token)).ifPresent(existing -> {
            if (!existing.isRevoked()) {
                existing.revoke();
                repository.save(existing);
            }
        });
    }

    /** Localiza e valida o token; não persiste nada. */
    @Transactional(readOnly = true)
    public UUID findValidUserId(String token) {
        return findValid(token).getUserId();
    }

    private RefreshToken findValid(String token) {
        RefreshToken existing =
                repository.findByTokenHash(sha256Hex(token)).orElseThrow(InvalidRefreshTokenException::new);
        if (existing.isRevoked() || existing.isExpired()) {
            throw new InvalidRefreshTokenException();
        }
        return existing;
    }

    private static String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
