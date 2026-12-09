package com.auxiliocasamento.users.application;

import com.auxiliocasamento.users.api.EventOwnershipQuery;
import com.auxiliocasamento.users.api.UserAuthApi;
import com.auxiliocasamento.users.api.UserCredentials;
import com.auxiliocasamento.users.api.UserDeletedEvent;
import com.auxiliocasamento.users.api.UserProfile;
import com.auxiliocasamento.users.api.UserPublicApi;
import com.auxiliocasamento.users.api.UserSummary;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import com.auxiliocasamento.users.dto.DeleteAccountRequest;
import com.auxiliocasamento.users.dto.UpdateProfileRequest;
import com.auxiliocasamento.users.dto.UserResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Serviço do módulo {@code users}; implementa a API pública consumida pelo
 * {@code auth} (spec {@code users.md} §8/§11) e o próprio perfil
 * ({@code GET/PATCH/DELETE /users/me}, §4).
 *
 * <p>O registro de contas <strong>não</strong> é feito aqui: o módulo
 * {@code auth} publica {@link com.auxiliocasamento.users.api.UserRegisteredEvent}
 * e o {@link UserRegisteredEventListener} cria a linha (spec {@code users.md} §5.1).
 */
@Service
public class UserService implements UserAuthApi, UserPublicApi {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Optional<EventOwnershipQuery> eventOwnership;
    private final ApplicationEventPublisher eventPublisher;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       Optional<EventOwnershipQuery> eventOwnership,
                       ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventOwnership = eventOwnership;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Perfil da conta do token (spec {@code users.md} §4, {@code GET /users/me}).
     * Token válido de conta que não existe → 401 {@code INVALID_TOKEN}.
     * Não consulta o {@code status}: conta inativa também é aceita.
     */
    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID id) {
        return userRepository.findById(id).map(this::toResponse)
                .orElseThrow(InvalidTokenException::new);
    }

    /**
     * Atualiza somente {@code name} e {@code avatarUrl} da conta do token
     * (spec {@code users.md} §4, {@code PATCH /users/me}).
     *
     * <p>Campo ausente preserva o valor; {@code avatarUrl} explícito {@code null}
     * remove o avatar; a validação do corpo (422) acontece antes, na camada web.
     * {@code updatedAt} só avança quando algum valor muda: sem mudança não há
     * {@code UPDATE} e o Hibernate não dispara {@code @PreUpdate} (§5, regra 5).
     */
    @Transactional
    public UserResponse updateProfile(UUID id, UpdateProfileRequest request) {
        User user = userRepository.findById(id).orElseThrow(InvalidTokenException::new);

        boolean changed = false;

        if (request.isNameSet() && request.getName() != null) {
            String trimmed = request.getName().trim();
            if (!trimmed.equals(user.getName())) {
                user.setName(trimmed);
                changed = true;
            }
        }

        if (request.isAvatarUrlSet()) {
            String newAvatar = request.getAvatarUrl(); // null explícito remove
            if (!Objects.equals(newAvatar, user.getAvatarUrl())) {
                user.setAvatarUrl(newAvatar);
                changed = true;
            }
        }

        if (changed) {
            userRepository.save(user);
        }
        return toResponse(user);
    }

    /**
     * Exclui de fato a conta do token (spec {@code users.md} §4, §5 regra 3 e
     * §7; {@code DELETE /users/me}).
     *
     * <p>Ordem: carrega a conta (401 {@code INVALID_TOKEN}), confere a senha
     * (401 {@code INVALID_CREDENTIALS}), consulta a porta de titularidade (409
     * {@code ACCOUNT_OWNS_EVENTS}), publica {@link UserDeletedEvent} — o
     * {@code notifications} precisa do vínculo ainda existente — e remove a
     * linha. A violação da FK {@code RESTRICT} (titularidade surgida depois da
     * verificação) responde o mesmo 409. Os refresh tokens saem em cascata
     * ({@code auth.md} §3).
     */
    @Transactional
    public void deleteAccount(UUID id, DeleteAccountRequest request) {
        User user = userRepository.findById(id).orElseThrow(InvalidTokenException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidPasswordException();
        }

        if (eventOwnership.isPresent() && eventOwnership.get().isOwner(id)) {
            throw new CannotDeleteEventOwnerException();
        }

        eventPublisher.publishEvent(new UserDeletedEvent(id));

        try {
            userRepository.delete(user);
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // corrida: a titularidade surgiu entre a verificação e o DELETE
            throw new CannotDeleteEventOwnerException();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserCredentials> findByEmail(String email) {
        return userRepository.findByEmail(email).map(this::toCredentials);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findById(UUID id) {
        return userRepository.findById(id).map(this::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserProfile> findProfiles(Collection<UUID> ids) {
        return userRepository.findAllById(ids).stream()
                .map(user -> new UserProfile(user.getId(), user.getName(), user.getAvatarUrl()))
                .toList();
    }

    private UserResponse toResponse(User user) {
        Instant createdAt = user.getCreatedAt() == null ? null : user.getCreatedAt().toInstant();
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getStatus(),
                user.isEmailVerified(),
                user.getAvatarUrl(),
                createdAt);
    }

    private UserCredentials toCredentials(User user) {
        return new UserCredentials(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getPasswordHash(),
                "ACTIVE".equals(user.getStatus()));
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getName(),
                "ACTIVE".equals(user.getStatus()));
    }
}
