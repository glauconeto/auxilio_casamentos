package com.auxiliocasamento.shared.web;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import java.io.IOException;

/**
 * Desserializador de {@code String} de todos os corpos JSON: recusa o texto com o caractere nulo
 * (spec {@code shared.md} §2). A falha de leitura chega ao cliente como 400
 * {@code MALFORMED_REQUEST}, pelo mapeamento de corpo ilegível do {@code GlobalExceptionHandler}.
 *
 * <p>Fora isso, comporta-se como o desserializador padrão do Jackson. A mensagem da falha não
 * reproduz o valor recebido.
 */
public class NoNullCharacterStringDeserializer extends StringDeserializer {

    public static final NoNullCharacterStringDeserializer INSTANCE = new NoNullCharacterStringDeserializer();

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String value = super.deserialize(parser, context);
        if (NullCharacters.in(value)) {
            context.reportInputMismatch(String.class, "texto com o caractere nulo (U+0000)");
        }
        return value;
    }
}
