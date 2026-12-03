/**
 * API pública do módulo {@code auth} — {@link com.auxiliocasamento.auth.api.AuthController}
 * é o endpoint de autenticação (spec {@code auth.md} §8).
 *
 * <p>{@code @NamedInterface} expõe o subpacote para outros módulos: módulos
 * <em>fechados</em> só expõem por padrão os tipos do pacote raiz (mesma regra
 * de {@code users/api}). O principal {@code AuthenticatedUser} <strong>não</strong>
 * fica aqui: pertence ao {@code shared} ({@code shared.md} §13, ADR-007).
 */
@NamedInterface
package com.auxiliocasamento.auth.api;

import org.springframework.modulith.NamedInterface;
