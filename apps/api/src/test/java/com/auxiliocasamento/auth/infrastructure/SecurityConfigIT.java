package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.auth.application.JwtService;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
        mvc.perform(get("/api/v1/__test/whoami")
                        .header("Authorization", "Bearer nao-e-um-jwt"))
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

        mvc.perform(get("/api/v1/__test/whoami")
                        .header("Authorization", "Bearer " + token))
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

    @Test
    @DisplayName("rotas públicas respondem sem token (validação, não 401)")
    void publicRoutes() throws Exception {
        mvc.perform(get("/rsvp/qualquer-link"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

        // Etapa 4: /auth/register existe — sem token ele valida o corpo (422),
        // não 401. CSRF desabilitado: POST sem token CSRF não pode virar 403.
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("POST /api/v1/registry/*/reserve é anônimo (spec auth.md §7)")
    void registryReserveIsAnonymous() throws Exception {
        mvc.perform(post("/api/v1/registry/qualquer/reserve"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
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
