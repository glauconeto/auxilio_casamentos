/**
 * Módulo de utilitários transversais, consumido por todos os demais módulos
 * (spec {@code shared.md} §10).
 *
 * <p>Marcado como {@link org.springframework.modulith.ApplicationModule.Type#OPEN}:
 * um módulo aberto não esconde internals — todos os tipos aqui são API para os
 * demais módulos (era o que a verificação do Modulith apontava para
 * {@code shared.dto.ErrorResponse}, consumido pelo {@code auth}).
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN, displayName = "Shared")
package com.auxiliocasamento.shared;

import org.springframework.modulith.ApplicationModule;
