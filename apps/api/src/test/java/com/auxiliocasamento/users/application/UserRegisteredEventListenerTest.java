package com.auxiliocasamento.users.application;

import com.auxiliocasamento.users.api.UserRegisteredEvent;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserRegisteredEventListener} — criação do {@code User} a partir do
 * evento publicado pelo {@code auth} (spec {@code users.md} §10).
 */
class UserRegisteredEventListenerTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserRegisteredEventListener listener =
            new UserRegisteredEventListener(userRepository);

    @Test
    @Tag("auth-core.AC-04")
    @Tag("auth-core.AV-04")
    @DisplayName("evento → linha User com e-mail/nome/hash recebidos e status ACTIVE")
    void criaUserAPartirDoEvento() {
        listener.on(new UserRegisteredEvent("novo@example.com", "Nova", "$2a$12$hash-abc"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("novo@example.com");
        assertThat(saved.getName()).isEqualTo("Nova");
        assertThat(saved.getPasswordHash()).isEqualTo("$2a$12$hash-abc");
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.isEmailVerified()).isFalse();
    }

    @Test
    @Tag("auth-core.AC-04")
    @Tag("auth-core.AV-05")
    @DisplayName("violação de unicidade propaga para quem publicou (o auth converte em 409)")
    void violacaoDeUnicidadePropaga() {
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException("users_email_key");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(violation);

        assertThatThrownBy(() -> listener.on(
                new UserRegisteredEvent("duplicado@example.com", "Dup", "$2a$12$h")))
                .isSameAs(violation);
    }
}
