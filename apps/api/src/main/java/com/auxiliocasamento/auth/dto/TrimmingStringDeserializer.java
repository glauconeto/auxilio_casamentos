package com.auxiliocasamento.auth.dto;

import com.auxiliocasamento.shared.web.NoNullCharacterStringDeserializer;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import java.io.IOException;

/**
 * Remove os espaços das pontas antes de a validação de {@code name} rodar
 * (spec {@code users.md} §5, regra 7, e {@code auth.md} §4): {@code @NotBlank}
 * e {@code @Size} enxergam o valor aparado, e é o valor aparado que se
 * persiste. Só o nome; e-mail e senha seguem com o tratamento próprio.
 */
public class TrimmingStringDeserializer extends JsonDeserializer<String> {

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        // mesma leitura dos demais campos de texto, inclusive a recusa do caractere nulo
        String value = NoNullCharacterStringDeserializer.INSTANCE.deserialize(parser, context);
        return value == null ? null : value.trim();
    }
}
