package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.auth.application.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP da documentação OpenAPI desabilitada (spec {@code api.md}
 * §12): sem {@code SPRINGDOC_ENABLED} o padrão é {@code false} e as quatro
 * rotas nem existem — 404 no envelope padrão, não 401.
 *
 * <p>O contexto pina {@code SPRINGDOC_ENABLED=false} para o resultado não
 * depender do ambiente de quem roda a suíte (feature api-docs-exposure,
 * plano 4): o fallback do {@code application.yml} garante o mesmo
 * comportamento quando a variável não está definida.
 */
@SpringBootTest(properties = "SPRINGDOC_ENABLED=false")
@AutoConfigureMockMvc
class SpringdocDisabledIT {

    private static final List<String> DOC_PATHS = List.of(
            "/swagger-ui.html",
            "/swagger-ui/index.html",
            "/v3/api-docs",
            "/v3/api-docs/swagger-config");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Test
    @Tag("api-docs-exposure.AC-01")
    @Tag("api-docs-exposure.AV-01")
    @DisplayName("SPRINGDOC_ENABLED no padrão/false: GET anônimo nos quatro caminhos → 404 NOT_FOUND")
    void docsAreNotFoundWithoutTheFlag() throws Exception {
        for (String path : DOC_PATHS) {
            mvc.perform(get(path))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }
    }

    @Test
    @Tag("api-docs-exposure.AC-01")
    @Tag("api-docs-exposure.AV-02")
    @DisplayName("SPRINGDOC_ENABLED=false: GET nos quatro caminhos com access token válido → 404 NOT_FOUND")
    void docsAreNotFoundEvenAuthenticated() throws Exception {
        // token assinado: autentica na cadeia de filtros (sem consulta ao banco)
        String token = jwtService.generateAccessToken(UUID.randomUUID());
        for (String path : DOC_PATHS) {
            mvc.perform(get(path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }
    }
}
