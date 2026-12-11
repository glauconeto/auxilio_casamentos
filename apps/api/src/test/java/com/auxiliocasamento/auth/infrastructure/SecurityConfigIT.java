package com.auxiliocasamento.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auxiliocasamento.auth.application.JwtService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

/**
 * Contrato HTTP da cadeia de segurança (spec {@code auth.md} §7 e
 * {@code shared.md} §2). Usa o Docker Compose para a aplicação subir.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigIT {

    private static final String FRONT_ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Test
    @Tag("auth-core.AC-29")
    @Tag("auth-core.AV-57")
    @DisplayName("healthcheck é público (usado pelo container Docker)")
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @Tag("auth-core.AC-25")
    @Tag("auth-core.AV-49")
    @Tag("shared-authenticated-user.AC-03")
    @Tag("shared-authenticated-user.AV-04")
    @DisplayName("rota protegida sem token → 401 no envelope padrão")
    void withoutToken() throws Exception {
        mvc.perform(get("/api/v1/__test/whoami"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("Autenticação necessária"));
    }

    @Test
    @Tag("auth-core.AC-26")
    @Tag("auth-core.AV-50")
    @Tag("shared-authenticated-user.AC-03")
    @Tag("shared-authenticated-user.AV-05")
    @DisplayName("token inválido → 401 informando o motivo, sem criar sessão")
    void invalidToken() throws Exception {
        mvc.perform(get("/api/v1/__test/whoami").header("Authorization", "Bearer nao-e-um-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("Access token inválido ou expirado"));
    }

    @Test
    @Tag("shared-authenticated-user.AC-03")
    @Tag("shared-authenticated-user.AV-05")
    @DisplayName("token expirado → 401 informando o motivo")
    void expiredToken() throws Exception {
        // mesmo segredo da aplicação, TTL 0: já nasce expirado
        JwtService expired = new JwtService(jwtSecret, 0);
        String token = expired.generateAccessToken(UUID.randomUUID());

        mvc.perform(get("/api/v1/__test/whoami").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.error.message").value("Access token inválido ou expirado"));
    }

    @Test
    @Tag("auth-core.AC-27")
    @Tag("auth-core.AV-53")
    @Tag("shared-authenticated-user.AC-02")
    @Tag("shared-authenticated-user.AC-03")
    @Tag("shared-authenticated-user.AV-02")
    @DisplayName("token válido → 200 com o userId e sem sessão (stateless)")
    void validToken() throws Exception {
        UUID userId = UUID.randomUUID();
        MvcResult result = mvc.perform(get("/api/v1/__test/whoami")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    // ------------------------------------------ feature auth-public-routes
    // Rotas públicas não exigem token da cadeia; o controller pode responder 401 de domínio.

    private static final String ERROR_CODE_PATH = "$.error.code";

    @Test
    @Tag("auth-public-routes.AC-01")
    @Tag("guests-rsvp.AC-07")
    @Tag("guests-rsvp.AV-09")
    @DisplayName(
            "GET e POST /api/v1/rsvp/{token} anônimos: 401 INVALID_RSVP_TOKEN do controller, nunca UNAUTHORIZED da cadeia")
    void rsvpTokenRoutesAreAnonymous() throws Exception {
        String body = "{\"attending\":true,\"companionsCount\":0}";
        mvc.perform(get("/api/v1/rsvp/abc"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath(ERROR_CODE_PATH).value("INVALID_RSVP_TOKEN"));
        mvc.perform(post("/api/v1/rsvp/abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath(ERROR_CODE_PATH).value("INVALID_RSVP_TOKEN"));
    }

    @Test
    @Tag("auth-public-routes.AC-02")
    @Tag("auth-public-routes.AV-02")
    @DisplayName("rotas públicas de presentes anônimas: 404 sem controller, nunca 401")
    void registryPublicRoutesAreAnonymous() throws Exception {
        for (RequestBuilder request : List.of(
                get("/api/v1/registry/public/abc"),
                post("/api/v1/registry/public/abc/items/1/reserve"),
                delete("/api/v1/registry/public/abc/items/1/reserve"))) {
            mvc.perform(request)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath(ERROR_CODE_PATH).value("NOT_FOUND"));
        }
    }

    @Test
    @Tag("auth-public-routes.AC-03")
    @Tag("auth-public-routes.AV-03")
    @DisplayName("métodos não listados nos três caminhos públicos → 401 UNAUTHORIZED")
    void unlistedMethodsRequireToken() throws Exception {
        List<RequestBuilder> requests = List.of(
                put("/api/v1/rsvp/abc"),
                patch("/api/v1/rsvp/abc"),
                delete("/api/v1/rsvp/abc"),
                post("/api/v1/registry/public/abc"),
                put("/api/v1/registry/public/abc"),
                patch("/api/v1/registry/public/abc"),
                delete("/api/v1/registry/public/abc"),
                get("/api/v1/registry/public/abc/items/1/reserve"),
                put("/api/v1/registry/public/abc/items/1/reserve"),
                patch("/api/v1/registry/public/abc/items/1/reserve"));
        for (var request : requests) {
            mvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath(ERROR_CODE_PATH).value("UNAUTHORIZED"));
        }
    }

    @Test
    @Tag("auth-public-routes.AC-04")
    @Tag("auth-public-routes.AV-04")
    @DisplayName("outros caminhos sob os prefixos públicos → 401 UNAUTHORIZED")
    void otherPathsUnderThePublicPrefixesRequireToken() throws Exception {
        for (String path : List.of(
                "/api/v1/rsvp",
                "/api/v1/rsvp/abc/extra",
                "/api/v1/registry/public",
                "/api/v1/registry/public/abc/items",
                "/api/v1/registry/public/abc/items/1")) {
            mvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath(ERROR_CODE_PATH).value("UNAUTHORIZED"));
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath(ERROR_CODE_PATH).value("UNAUTHORIZED"));
        }
    }

    @Test
    @Tag("auth-public-routes.AC-05")
    @Tag("auth-public-routes.AV-05")
    @DisplayName("GET e POST /rsvp/{token} fora de /api/v1 deixam de ser anônimos → 401")
    void legacyRsvpOutsideApiRequiresToken() throws Exception {
        for (RequestBuilder request : List.of(get("/rsvp/abc"), post("/rsvp/abc"))) {
            mvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath(ERROR_CODE_PATH).value("UNAUTHORIZED"));
        }
    }

    @Test
    @Tag("auth-public-routes.AC-06")
    @Tag("auth-public-routes.AV-06")
    @DisplayName("POST /api/v1/registry/{id}/reserve deixa de ser anônimo → 401")
    void legacyRegistryReserveRequiresToken() throws Exception {
        mvc.perform(post("/api/v1/registry/abc/reserve"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath(ERROR_CODE_PATH).value("UNAUTHORIZED"));
    }

    @Test
    @Tag("auth-public-routes.AC-07")
    @Tag("auth-public-routes.AV-07")
    @DisplayName("register, login e refresh sem token chegam à validação (422); health anônimo → 200")
    void authAndHealthRoutesRemainAnonymous() throws Exception {
        // CSRF desabilitado: POST sem token CSRF não pode virar 403.
        for (String path : List.of("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh")) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        }

        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @Tag("auth-core.AC-30")
    @Tag("auth-core.AV-58")
    @DisplayName("CORS: origin do front-end liberada, outras bloqueadas")
    void cors() throws Exception {
        mvc.perform(options("/api/v1/__test/whoami")
                        .header("Origin", FRONT_ORIGIN)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", FRONT_ORIGIN));

        mvc.perform(options("/api/v1/__test/whoami")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
