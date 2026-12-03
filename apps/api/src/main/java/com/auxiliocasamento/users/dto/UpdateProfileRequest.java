package com.auxiliocasamento.users.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;

import java.util.Optional;

/**
 * Corpo do {@code PATCH /api/v1/users/me} (spec {@code users.md} §3).
 *
 * <p>Cada campo distingue <strong>ausente</strong>, <strong>{@code null}
 * explícito</strong> e <strong>valor</strong> — um record comum não expressa
 * essa diferença:
 *
 * <ul>
 *   <li>ausente → o campo fica {@code null} (o setter não é chamado) e o valor
 *       atual é preservado;</li>
 *   <li>{@code null} explícito → {@link Optional#empty()}: inválido para
 *       {@code name}, remove o avatar em {@code avatarUrl};</li>
 *   <li>valor → {@link Optional#of(String)}.</li>
 * </ul>
 *
 * <p>A validação é de classe ({@link ValidProfileUpdate}): Bean Validation
 * aplicada aos campos não distingue ausente de {@code null}. Campos fora do
 * contrato da rota (e-mail, senha, hash, status, verificação) são ignorados —
 * a implementação não os lê.
 */
@Getter
@ValidProfileUpdate
public class UpdateProfileRequest {

    /** {@code null} = ausente; vazio = {@code null} explícito (inválido). */
    private String name;

    /** {@code null} = ausente; vazio = {@code null} explícito (remove o avatar). */
    private String avatarUrl;

    @JsonIgnore
    private boolean nameSet;

    @JsonIgnore
    private boolean avatarUrlSet;

    @JsonSetter
    public void setName(String name) {
        this.name = name;
        this.nameSet = true;
    }

    @JsonSetter
    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
        this.avatarUrlSet = true;
    }
}
