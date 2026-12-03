package com.auxiliocasamento.auth.infrastructure;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP da documentação OpenAPI habilitada (spec {@code api.md}
 * §12): com {@code SPRINGDOC_ENABLED=true} a UI e a spec são anônimas, e o
 * acesso às demais rotas não muda.
 *
 * <p>Roda contra o ambiente do Docker Compose — AGENTS.md §5.
 */
@SpringBootTest(properties = "SPRINGDOC_ENABLED=true")
@AutoConfigureMockMvc
class SpringdocEnabledIT {

    @Autowired
    private MockMvc mvc;

    @Test
    @Tag("api-docs-exposure.AC-02")
    @Tag("api-docs-exposure.AV-03")
    @DisplayName("SPRINGDOC_ENABLED=true: /v3/api-docs anônimo → 200 com openapi e /api/v1/auth/login; swagger-config → 200")
    void apiDocsAreServedAnonymously() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login']").exists());

        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk());
    }

    @Test
    @Tag("api-docs-exposure.AC-03")
    @Tag("api-docs-exposure.AV-04")
    @DisplayName("SPRINGDOC_ENABLED=true: /swagger-ui.html → 302 para index.html, que responde 200 com HTML")
    void swaggerUiRedirectsAndServesHtml() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));

        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    @Tag("api-docs-exposure.AC-04")
    @Tag("api-docs-exposure.AV-05")
    @DisplayName("habilitar a documentação não muda as demais rotas: protegida sem token → 401; health anônimo → 200")
    void enablingDocsDoesNotAffectOtherRoutes() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
