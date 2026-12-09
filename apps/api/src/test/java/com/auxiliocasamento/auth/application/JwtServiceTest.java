package com.auxiliocasamento.auth.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    /** >= 32 bytes, exigido para HS256. */
    private static final String SECRET = "dev-only-jwt-secret-not-for-production-0123456789";

    private final JwtService jwtService = new JwtService(SECRET, 15);

    @Test
    @Tag("auth-core.AC-22")
    @Tag("auth-core.AV-42")
    @DisplayName("emite token assinado cujo subject é o userId")
    void issuesTokenWithCorrectSubject() {
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId);

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(jwtService.getUserId(token)).isEqualTo(userId);
        assertThat(jwtService.isValid(token)).isTrue();
    }

    @Test
    @Tag("auth-core.AC-22")
    @Tag("auth-core.AV-43")
    @DisplayName("access token não contém dados além de sub/iat/exp")
    void payloadMinimal() {
        String token = jwtService.generateAccessToken(UUID.randomUUID());

        String payload = new String(java.util.Base64.getUrlDecoder()
                .decode(token.split("\\.")[1]));

        assertThat(payload).contains("sub").contains("iat").contains("exp");
        assertThat(payload).doesNotContain("role").doesNotContain("password").doesNotContain("email");
    }

    @Test
    @Tag("auth-core.AC-23")
    @Tag("auth-core.AV-44")
    @DisplayName("expira em 15 minutos (900 s) — config padrão")
    void expiresIn() {
        assertThat(jwtService.getExpiresInSeconds()).isEqualTo(15 * 60);
        assertThat(jwtService.getAccessTtl()).hasSeconds(15 * 60);
    }

    @Test
    @Tag("auth-core.AC-24")
    @Tag("auth-core.AV-45")
    @DisplayName("token não assinado por nós é rejeitado")
    void tokenFromOtherSigner() {
        JwtService attacker = new JwtService(SECRET + "-other", 15);
        String forged = attacker.generateAccessToken(UUID.randomUUID());

        assertThatThrownBy(() -> jwtService.getUserId(forged))
                .isInstanceOf(InvalidTokenException.class);
        assertThat(jwtService.isValid(forged)).isFalse();
    }

    @Test
    @Tag("auth-core.AC-24")
    @Tag("auth-core.AV-46")
    @DisplayName("token adulterado (payload trocado) é rejeitado")
    void tamperedToken() {
        String valid = jwtService.generateAccessToken(UUID.randomUUID());
        String[] parts = valid.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".AAAA" + parts[2].substring(4);

        assertThatThrownBy(() -> jwtService.getUserId(tampered))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    @Tag("auth-core.AC-24")
    @Tag("auth-core.AV-47")
    @DisplayName("lixo/expirado nunca propaga a exceção original do jjwt")
    void garbageDoesNotLeakJjwtException() {
        assertThatThrownBy(() -> jwtService.getUserId("nao-e-um-jwt"))
                .isInstanceOf(InvalidTokenException.class)
                .isNotInstanceOf(io.jsonwebtoken.JwtException.class);
        assertThat(jwtService.isValid("nao-e-um-jwt")).isFalse();
    }

    @Test
    @Tag("auth-core.AC-24")
    @Tag("auth-core.AV-48")
    @DisplayName("token expirado é rejeitado (TTL = 0)")
    void expiredToken() {
        JwtService expired = new JwtService(SECRET, 0);
        String token = expired.generateAccessToken(UUID.randomUUID());

        assertThat(expired.isValid(token)).isFalse();
        assertThatThrownBy(() -> expired.getUserId(token))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    @DisplayName("segredo com menos de 32 bytes é recusado na construção")
    void weakSecret() {
        assertThatThrownBy(() -> new JwtService("change-me-in-production-please", 15))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
    }
}
