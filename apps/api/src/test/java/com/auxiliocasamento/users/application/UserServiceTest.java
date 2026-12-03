package com.auxiliocasamento.users.application;

import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import com.auxiliocasamento.users.dto.UpdateProfileRequest;
import com.auxiliocasamento.users.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regras de perfil do {@code UserService} (spec {@code users.md} §4, §5):
 * aplicação seletiva de name/avatar, preservação de {@code updatedAt} quando
 * nada muda e recusa de conta inexistente.
 */
class UserServiceTest {

    private static final OffsetDateTime CREATED_AT = OffsetDateTime.parse("2026-12-01T10:15:30Z");

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = new UserService(userRepository);

    private static User newUser() {
        User user = new User("ana@example.com", "Ana", "$2a$hash");
        user.setId(UUID.randomUUID());
        user.setCreatedAt(CREATED_AT);
        user.setUpdatedAt(CREATED_AT);
        user.setAvatarUrl("https://exemplo.com/foto.png");
        return user;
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
}
