package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.auth.domain.RefreshToken;
import com.auxiliocasamento.auth.domain.RefreshTokenRepository;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integração contra o ambiente do Docker Compose (Postgres + Flyway).
 * Subir antes: {@code docker compose -f infra/compose/docker-compose.yml up -d postgres redis rabbitmq}
 *
 * <p>Cada teste roda em transação e sofre rollback — nada é persistido no banco do compose.
 * O usuário referenciado pelo refresh token é criado em cada teste (FK em {@code users}).
 */
@SpringBootTest
@Transactional
class RefreshTokenServiceIT {

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private RefreshTokenRepository repository;

    @Autowired
    private UserRepository users;

    private UUID userId;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        User user = users.save(new User(
                "it-" + UUID.randomUUID() + "@example.com",
                "Usuário IT",
                "$2a$12$hash-de-teste"));
        userId = user.getId();
    }

    @Test
    @Tag("auth-core.AC-16")
    @Tag("auth-core.AV-31")
    @DisplayName("emite token de 64 chars e persiste apenas o hash SHA-256")
    void issuesAndStoresOnlyTheHash() {
        IssuedRefreshToken issued = service.issue(userId, "curl/8", "127.0.0.1");

        assertThat(issued.token()).hasSize(64);
        assertThat(issued.userId()).isEqualTo(userId);

        List<RefreshToken> stored = repository.findAll();
        assertThat(stored).hasSize(1);
        assertThat(stored.get(0).getTokenHash()).hasSize(64);
        assertThat(stored.get(0).getTokenHash()).isNotEqualTo(issued.token());
        assertThat(stored.get(0).getTokenHash()).isEqualTo(RefreshTokenService.sha256Hex(issued.token()));
        assertThat(stored.get(0).getExpiresAt()).isAfter(OffsetDateTime.now());
        assertThat(stored.get(0).isRevoked()).isFalse();
    }

    @Test
    @Tag("auth-core.AC-14")
    @Tag("auth-core.AV-26")
    @DisplayName("rotação revoga o token antigo e emite um novo para o mesmo usuário")
    void rotationRevokesOldAndIssuesNew() {
        IssuedRefreshToken first = service.issue(userId, null, null);

        IssuedRefreshToken second = service.rotate(first.token(), "curl/8", "127.0.0.1");

        assertThat(second.token()).isNotEqualTo(first.token());
        assertThat(second.userId()).isEqualTo(userId);

        List<RefreshToken> stored = repository.findAll();
        assertThat(stored).hasSize(2);
        assertThat(stored.stream().filter(RefreshToken::isRevoked)).hasSize(1);
    }

    @Test
    @Tag("auth-core.AC-15")
    @Tag("auth-core.AV-27")
    @DisplayName("token já revogado não pode ser rotacionado de novo")
    void revokedTokenCannotBeRotated() {
        IssuedRefreshToken issued = service.issue(userId, null, null);
        service.revoke(issued.token());

        assertThatThrownBy(() -> service.rotate(issued.token(), null, null))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    @Tag("auth-core.AC-15")
    @Tag("auth-core.AV-28")
    @DisplayName("token desconhecido é rejeitado com mensagem única (sem enumeração)")
    void unknownToken() {
        String unknown = RefreshTokenService.sha256Hex("qualquer-coisa");

        assertThatThrownBy(() -> service.rotate(unknown, null, null))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Refresh token inválido");
    }

    @Test
    @Tag("auth-core.AC-15")
    @Tag("auth-core.AV-29")
    @DisplayName("token expirado é rejeitado")
    void expiredToken() {
        RefreshToken expired = RefreshToken.issue(
                userId, RefreshTokenService.sha256Hex("velho"),
                OffsetDateTime.now().minusMinutes(1), null, null);
        repository.save(expired);

        assertThatThrownBy(() -> service.rotate("velho", null, null))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    @Tag("auth-core.AC-18")
    @Tag("auth-core.AV-36")
    @DisplayName("logout é idempotente")
    void logoutIsIdempotent() {
        IssuedRefreshToken issued = service.issue(userId, null, null);

        service.revoke(issued.token());
        service.revoke(issued.token()); // segunda chamada não pode estourar

        assertThat(repository.findByTokenHash(RefreshTokenService.sha256Hex(issued.token())))
                .hasValueSatisfying(token -> assertThat(token.isRevoked()).isTrue());
    }

    @Test
    @Tag("auth-core.AC-16")
    @Tag("auth-core.AV-32")
    @DisplayName("dois usuários têm tokens independentes")
    void independentUsers() {
        UUID other = users.save(new User(
                "it2-" + UUID.randomUUID() + "@example.com",
                "Outro Usuário IT",
                "$2a$12$hash-de-teste")).getId();
        IssuedRefreshToken mine = service.issue(userId, null, null);
        IssuedRefreshToken theirs = service.issue(other, null, null);

        assertThat(service.findValidUserId(mine.token())).isEqualTo(userId);
        assertThat(service.findValidUserId(theirs.token())).isEqualTo(other);
    }
}
