package com.auxiliocasamento.users.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.auxiliocasamento.users.api.EventOwnershipQuery;
import com.auxiliocasamento.users.api.UserDeletedEvent;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import com.auxiliocasamento.users.dto.DeleteAccountRequest;
import com.auxiliocasamento.users.dto.UpdateProfileRequest;
import com.auxiliocasamento.users.dto.UserResponse;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Regras de perfil do {@code UserService} (spec {@code users.md} §4, §5 e §7):
 * aplicação seletiva de name/avatar, preservação de {@code updatedAt} quando
 * nada muda, exclusão de conta com confirmação de senha e recusa de conta
 * inexistente ou de titular de evento.
 */
class UserServiceTest {

    private static final OffsetDateTime CREATED_AT = OffsetDateTime.parse("2026-12-01T10:15:30Z");
    private static final String PASSWORD = "senha-certa";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final UserService userService =
            new UserService(userRepository, passwordEncoder, Optional.empty(), eventPublisher);

    private static User newUser() {
        User user = new User("ana@example.com", "Ana", "$2a$hash");
        user.setId(UUID.randomUUID());
        user.setCreatedAt(CREATED_AT);
        user.setUpdatedAt(CREATED_AT);
        user.setAvatarUrl("https://exemplo.com/foto.png");
        return user;
    }

    /** Conta com senha real (BCrypt) para os testes de exclusão. */
    private User userWithPassword() {
        User user = new User("ana@example.com", "Ana", passwordEncoder.encode(PASSWORD));
        user.setId(UUID.randomUUID());
        user.setCreatedAt(CREATED_AT);
        user.setUpdatedAt(CREATED_AT);
        return user;
    }

    private UserService userServiceWithOwnership(EventOwnershipQuery query) {
        return new UserService(userRepository, passwordEncoder, Optional.of(query), eventPublisher);
    }

    private static UpdateProfileRequest request(String name, String avatarUrl) {
        UpdateProfileRequest request = new UpdateProfileRequest();
        if (name != null) {
            request.setName(name);
        }
        if (avatarUrl != null) {
            request.setAvatarUrl(avatarUrl);
        }
        return request;
    }

    @Test
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-26")
    @DisplayName("getProfile devolve os sete campos persistidos, com avatar e createdAt")
    void getProfileMapsAllFields() {
        User user = newUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UserResponse response = userService.getProfile(user.getId());

        assertThat(response.id()).isEqualTo(user.getId());
        assertThat(response.email()).isEqualTo("ana@example.com");
        assertThat(response.name()).isEqualTo("Ana");
        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(response.emailVerified()).isFalse();
        assertThat(response.avatarUrl()).isEqualTo("https://exemplo.com/foto.png");
        assertThat(response.createdAt()).isEqualTo(CREATED_AT.toInstant());
    }

    @Test
    @Tag("users-profile.AC-11")
    @DisplayName("getProfile de conta inexistente lança InvalidTokenException (401 INVALID_TOKEN)")
    void getProfileWithUnknownAccountThrowsInvalidToken() {
        UUID unknownAccountId = UUID.randomUUID();
        when(userRepository.findById(unknownAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getProfile(unknownAccountId))
                .isInstanceOf(InvalidTokenException.class)
                .satisfies(ex -> {
                    InvalidTokenException e = (InvalidTokenException) ex;
                    assertThat(e.getStatus().value()).isEqualTo(401);
                    assertThat(e.getCode()).isEqualTo("INVALID_TOKEN");
                });
    }

    @Test
    @Tag("users-profile.AC-03")
    @Tag("users-profile.AC-04")
    @Tag("users-profile.AV-13")
    @DisplayName("updateProfile altera só o name (aparado) e preserva o avatar")
    void updateProfileChangesOnlyTrimmedName() {
        User user = newUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UserResponse response = userService.updateProfile(user.getId(), request("  Maria  ", null));

        assertThat(user.getName()).isEqualTo("Maria");
        assertThat(user.getAvatarUrl()).isEqualTo("https://exemplo.com/foto.png");
        assertThat(response.name()).isEqualTo("Maria");
        verify(userRepository).save(user);
    }

    @Test
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AV-03")
    @DisplayName("updateProfile com avatarUrl null explícito remove o avatar")
    void updateProfileWithExplicitNullAvatarRemovesIt() {
        User user = newUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setAvatarUrl(null); // null explícito: setado, valor nulo

        UserResponse response = userService.updateProfile(user.getId(), request);

        assertThat(user.getAvatarUrl()).isNull();
        assertThat(response.avatarUrl()).isNull();
        assertThat(user.getName()).isEqualTo("Ana");
        verify(userRepository).save(user);
    }

    @Test
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AC-09")
    @Tag("users-profile.AV-01")
    @DisplayName("updateProfile sem campos (corpo {}) não grava nada: updatedAt preservado")
    void updateProfileWithEmptyBodyDoesNotSave() {
        User user = newUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UserResponse response = userService.updateProfile(user.getId(), new UpdateProfileRequest());

        assertThat(response.name()).isEqualTo("Ana");
        assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
        verify(userRepository, never()).save(any());
    }

    @Test
    @Tag("users-profile.AC-09")
    @Tag("users-profile.AV-22")
    @DisplayName("updateProfile com valores repetidos (nome com espaços) não grava: updatedAt preservado")
    void updateProfileWithRepeatedValuesDoesNotSave() {
        User user = newUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UserResponse response = userService.updateProfile(user.getId(), request("  Ana  ", null));

        assertThat(response.name()).isEqualTo("Ana");
        assertThat(user.getUpdatedAt()).isEqualTo(CREATED_AT);
        verify(userRepository, never()).save(any());
    }

    @Test
    @Tag("users-profile.AC-11")
    @DisplayName("updateProfile de conta inexistente lança InvalidTokenException (401 INVALID_TOKEN)")
    void updateProfileWithUnknownAccountThrowsInvalidToken() {
        UUID unknownAccountId = UUID.randomUUID();
        when(userRepository.findById(unknownAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateProfile(unknownAccountId, new UpdateProfileRequest()))
                .isInstanceOf(InvalidTokenException.class);
    }

    // ------------------------------------------------------- exclusão de conta

    @Test
    @Tag("users-account-deletion.AC-01")
    @Tag("users-account-deletion.AC-06")
    @Tag("users-account-deletion.AV-07")
    @DisplayName("deleteAccount remove a conta e publica UserDeletedEvent com o userId")
    void deleteAccountRemovesAndPublishesEvent() {
        User user = userWithPassword();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.deleteAccount(user.getId(), new DeleteAccountRequest(PASSWORD));

        verify(userRepository).delete(user);
        verify(userRepository).flush();
        ArgumentCaptor<UserDeletedEvent> captor = ArgumentCaptor.forClass(UserDeletedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo(user.getId());
    }

    @Test
    @Tag("users-account-deletion.AC-02")
    @DisplayName("deleteAccount com senha errada → 401 INVALID_CREDENTIALS sem remover nada")
    void deleteAccountWithWrongPasswordIsRefused() {
        User user = userWithPassword();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.deleteAccount(user.getId(), new DeleteAccountRequest("senha-errada")))
                .isInstanceOfSatisfying(InvalidPasswordException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("INVALID_CREDENTIALS");
                    assertThat(ex.getMessage()).isEqualTo("Credenciais inválidas");
                });

        verify(userRepository, never()).delete(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @Tag("users-account-deletion.AC-03")
    @DisplayName("deleteAccount de conta inexistente → 401 INVALID_TOKEN")
    void deleteAccountOfUnknownAccountIsRefused() {
        UUID unknownAccountId = UUID.randomUUID();
        when(userRepository.findById(unknownAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteAccount(unknownAccountId, new DeleteAccountRequest(PASSWORD)))
                .isInstanceOfSatisfying(
                        InvalidTokenException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("INVALID_TOKEN"));

        verify(userRepository, never()).delete(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @Tag("users-account-deletion.AC-04")
    @Tag("users-account-deletion.AV-05")
    @DisplayName("deleteAccount de titular de evento → 409 ACCOUNT_OWNS_EVENTS sem remover nada")
    void deleteAccountOfEventOwnerIsRefused() {
        User user = userWithPassword();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        UserService service = userServiceWithOwnership(ownerId -> true);

        assertThatThrownBy(() -> service.deleteAccount(user.getId(), new DeleteAccountRequest(PASSWORD)))
                .isInstanceOfSatisfying(
                        CannotDeleteEventOwnerException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_OWNS_EVENTS"));

        verify(userRepository, never()).delete(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @Tag("users-account-deletion.AC-05")
    @DisplayName("deleteAccount mapeia a violação da FK RESTRICT (corrida) para 409 ACCOUNT_OWNS_EVENTS")
    void deleteAccountMapsForeignKeyRaceTo409() {
        User user = userWithPassword();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        doThrow(new DataIntegrityViolationException("events_owner_id_fkey"))
                .when(userRepository)
                .flush();

        assertThatThrownBy(() -> userService.deleteAccount(user.getId(), new DeleteAccountRequest(PASSWORD)))
                .isInstanceOfSatisfying(
                        CannotDeleteEventOwnerException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_OWNS_EVENTS"));
    }
}
