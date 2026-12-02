package com.auxiliocasamento.users.application;

import com.auxiliocasamento.users.api.UserAuthApi;
import com.auxiliocasamento.users.api.UserCredentials;
import com.auxiliocasamento.users.api.UserSummary;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Serviço do módulo {@code users}; implementa a API pública consumida pelo
 * {@code auth} (spec {@code users.md} §8/§11).
 *
 * <p>O registro de contas <strong>não</strong> é mais feito aqui: o módulo
 * {@code auth} publica {@link com.auxiliocasamento.users.api.UserRegisteredEvent}
 * e o {@link UserRegisteredEventListener} cria a linha (spec {@code users.md} §5.1).
 * Operações de perfil (nome/avatar, exclusão LGPD) virão com o {@code UserController}.
 */
@Service
public class UserService implements UserAuthApi {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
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

    private UserCredentials toCredentials(User user) {
        return new UserCredentials(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getPasswordHash(),
                "ACTIVE".equals(user.getStatus()));
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(user.getId(), user.getEmail(), user.getName());
    }
}
