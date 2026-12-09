package com.auxiliocasamento.shared.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declara, no parâmetro {@link PageQuery} de uma listagem paginada, os campos de
 * {@code sort} aceitos e a ordenação padrão (spec {@code api.md} §4: cada spec de
 * módulo define os seus).
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface PageSort {

    /** Campos aceitos em {@code sort} (nomes das propriedades da entidade). */
    String[] fields();

    /** Ordenação padrão, no formato {@code campo,direção}. */
    String defaultSort();
}
