package com.auxiliocasamento.shared.web;

/**
 * Caractere nulo (U+0000) em texto recebido (spec {@code shared.md} §2): o PostgreSQL não o
 * armazena em colunas de texto, então a API o recusa na entrada em vez de deixar o banco falhar.
 */
public final class NullCharacters {

    private NullCharacters() {}

    /** true se o texto contém o caractere nulo; {@code null} não contém. */
    public static boolean in(String text) {
        return text != null && text.indexOf('\u0000') >= 0;
    }
}
