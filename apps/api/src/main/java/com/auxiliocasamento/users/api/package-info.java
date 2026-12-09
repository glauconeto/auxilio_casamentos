/**
 * API pública do módulo {@code users} — consumida pelo {@code auth}
 * ({@code UserAuthApi}, {@code UserRegisteredEvent} e as projeções de
 * identidade/credenciais) e pelo {@code events} ({@code UserPublicApi} e a porta
 * {@code EventOwnershipQuery}); spec {@code users.md} §11.
 *
 * <p>{@code @NamedInterface} é obrigatório aqui: módulos <em>fechados</em> só
 * expõem por padrão os tipos do pacote raiz do módulo — sem esta anotação, o
 * {@code ApplicationModules.verify()} reprova o {@code auth} por "depend on
 * non-exposed type" mesmo sendo este o pacote {@code api}.
 */
@NamedInterface
package com.auxiliocasamento.users.api;

import org.springframework.modulith.NamedInterface;
