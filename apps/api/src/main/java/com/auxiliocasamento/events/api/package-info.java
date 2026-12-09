/**
 * API pública do módulo {@code events}: eventos de domínio publicados
 * ({@code EventCreatedEvent}, {@code EventDeletedEvent}; spec {@code events.md} §7).
 *
 * <p>{@code @NamedInterface}: módulos fechados só expõem por padrão o pacote raiz.
 */
@NamedInterface
package com.auxiliocasamento.events.api;

import org.springframework.modulith.NamedInterface;
