package com.auxiliocasamento.users.application;

import com.auxiliocasamento.users.api.UserRegisteredEvent;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Cria o registro {@code User} ao receber {@link UserRegisteredEvent},
 * publicado pelo módulo {@code auth} (spec {@code users.md} §5.1/§6).
 *
 * <p>Executa <strong>sincronamente</strong> na mesma transação do registro: o
 * {@code auth} precisa que a conta exista para emitir os tokens em seguida.
 *
 * <p>Corrida de e-mail único: o {@code auth} faz a pré-checagem, mas dois
 * registros simultâneos com o mesmo e-mail podem passar por ela — nesse caso a
 * constraint UNIQUE da tabela dispara {@link DataIntegrityViolationException},
 * que sobe pelo {@code publishEvent} até o {@code auth}, que a converte em 409.
 * Por isso este listener <strong>não</strong> trata a violação: ele não pode
 * lançar exceções do módulo {@code auth} (criaria ciclo de módulos).
 */
@Component
public class UserRegisteredEventListener {

    private final UserRepository userRepository;

    public UserRegisteredEventListener(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @EventListener
    public void on(UserRegisteredEvent event) {
        // saveAndFlush: o INSERT precisa acontecer dentro do dispatch do evento
        // para que a constraint unique seja acionada antes de o auth continuar.
        userRepository.saveAndFlush(new User(
                event.email(),
                event.name(),
                event.passwordHash()));
    }
}
