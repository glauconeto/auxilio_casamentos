/**
 * API pública do módulo {@code auth} — {@link AuthenticatedUser} é o principal
 * de segurança consumido pelos demais módulos (spec {@code auth.md} §11).
 *
 * <p>{@code @NamedInterface} expõe o subpacote para outros módulos: módulos
 * <em>fechados</em> só expõem por padrão os tipos do pacote raiz (mesma regra
 * de {@code users/api}).
 */
@NamedInterface
package com.auxiliocasamento.auth.api;

import org.springframework.modulith.NamedInterface;
