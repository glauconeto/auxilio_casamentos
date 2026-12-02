package com.auxiliocasamento.auth.application;

import com.auxiliocasamento.shared.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * E-mail já cadastrado no registro → 409 (spec {@code auth.md} §9).
 *
 * <p>Movido de {@code users/application} para cá na Etapa 3: quem verifica a
 * unicidade agora é o {@code auth} (pré-checagem via {@code UserAuthApi}).
 * A mensagem não inclui o valor do e-mail (LGPD — spec §6).
 */
public class EmailAlreadyInUseException extends ApiException {

    public EmailAlreadyInUseException() {
        super(HttpStatus.CONFLICT, "EMAIL_ALREADY_IN_USE", "E-mail já cadastrado");
    }
}
