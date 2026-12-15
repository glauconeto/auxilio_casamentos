package com.auxiliocasamento.shared.config;

import com.auxiliocasamento.shared.web.NoNullCharacterStringDeserializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Ajustes do {@code ObjectMapper} da aplicação. O Spring Boot registra todo bean {@link Module}
 * no mapper que lê os corpos das requisições.
 */
@Configuration
public class JacksonConfig {

    /** Todo campo de texto de corpo JSON recusa o caractere nulo (spec {@code shared.md} §2). */
    @Bean
    public Module nullCharacterRejectingModule() {
        return new SimpleModule("null-character-rejecting")
                .addDeserializer(String.class, NoNullCharacterStringDeserializer.INSTANCE);
    }
}
