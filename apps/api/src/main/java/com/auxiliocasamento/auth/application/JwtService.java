package com.auxiliocasamento.auth.application;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;

/**
 * Emissão e validação dos access tokens JWT (HS256, TTL curto).
 *
 * <p>Payload mínimo conforme ADR-005: {@code sub} (userId), {@code iat}, {@code exp}.
 * Papéis (RBAC) <strong>não</strong> entram no token — ver {@link com.auxiliocasamento.auth.domain.Role}.
 */
@Service
public class JwtService {

    /** HS256 exige chave de no mínimo 256 bits (RFC 7518). */
    static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final Duration accessTtl;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-ttl-minutes}") long accessTtlMinutes) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "app.jwt.secret deve ter pelo menos " + MIN_SECRET_BYTES + " caracteres para HS256");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.accessTtl = Duration.ofMinutes(accessTtlMinutes);
    }

    /** Gera um novo access token para o usuário. */
    public String generateAccessToken(UUID userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTtl)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Extrai o {@code userId} do token; lança {@link InvalidTokenException} se inválido/expirado. */
    public UUID getUserId(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return UUID.fromString(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Access token inválido ou expirado", e);
        }
    }

    /** true se o token é válido e não expirado. Nunca lança exceção. */
    public boolean isValid(String token) {
        try {
            getUserId(token);
            return true;
        } catch (InvalidTokenException e) {
            return false;
        }
    }

    /** Segundos até o access token expirar — campo {@code expiresIn} do {@code AuthResponse}. */
    public long getExpiresInSeconds() {
        return accessTtl.toSeconds();
    }

    public Duration getAccessTtl() {
        return accessTtl;
    }
}
