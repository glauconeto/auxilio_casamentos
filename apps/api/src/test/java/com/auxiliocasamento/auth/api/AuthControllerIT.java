package com.auxiliocasamento.auth.api;

import com.auxiliocasamento.auth.dto.AuthResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.hamcrest.Matchers.matchesPattern;

/**
 * Contrato HTTP de {@code /api/v1/auth} (spec {@code auth.md} §5): status,
 * envelope de erro e encadeamento token → /me → refresh → logout.
 *
 * <p>Roda contra o ambiente do Docker Compose (Postgres + Redis + Flyway) —
 * AGENTS.md §5. Cada caso usa um {@code X-Forwarded-For} próprio para isolar o
 * contador de rate limit no Redis.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerIT {

    private static final String PASSWORD = "senha-secreta-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static String novoEmail() {
        return "ctrl-" + UUID.randomUUID() + "@example.com";
    }

    /** IP único por teste: o rate limit de login é por IP (spec §5 /login). */
    private static String novoIp() {
        return "ip-" + UUID.randomUUID();
    }

    private static String registerBody(String email) {
        return "{\"email\":\"" + email + "\",\"name\":\"Ana Silva\",\"password\":\"" + PASSWORD + "\"}";
    }

    private AuthResponse register(String email, String ip) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    @Test
    @Tag("auth-core.AC-01")
    @Tag("auth-core.AC-19")
    @Tag("auth-core.AV-01")
    @DisplayName("POST /register → 201 com tokens; /me com o access token → 200")
    void registerEMe() throws Exception {
        String email = novoEmail();
        String ip = novoIp();

        AuthResponse registered = register(email, ip);

        assertThat(registered.accessToken()).isNotBlank();
        assertThat(registered.refreshToken()).hasSize(64);
        assertThat(registered.expiresIn()).isPositive();
        assertThat(registered.user().email()).isEqualTo(email);

        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + registered.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(registered.user().id().toString()))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    @Tag("auth-core.AC-05")
    @Tag("auth-core.AV-06")
    @DisplayName("POST /register duplicado → 409 EMAIL_ALREADY_IN_USE")
    void registerDuplicado() throws Exception {
        String email = novoEmail();
        register(email, novoIp());

        mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", novoIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_IN_USE"));
    }

    @Test
    @Tag("auth-core.AC-07")
    @Tag("auth-core.AV-11")
    @DisplayName("POST /register com dados inválidos → 422 VALIDATION_ERROR com os campos")
    void registerInvalido() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"sem-arroba\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[?(@.field == 'email')]").isNotEmpty())
                .andExpect(jsonPath("$.error.details[?(@.field == 'password')]").isNotEmpty());
    }

    @Test
    @Tag("auth-core.AC-08")
    @Tag("auth-core.AV-12")
    @DisplayName("6º registro do mesmo IP no minuto → 429 RATE_LIMITED")
    void registerRateLimit() throws Exception {
        String ip = novoIp();

        for (int tentativa = 0; tentativa < 5; tentativa++) {
            mvc.perform(post("/api/v1/auth/register")
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerBody(novoEmail())))
                    .andExpect(status().isCreated());
        }

        mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(novoEmail())))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(header().string("Retry-After", matchesPattern("\\d+")));
    }

    @Test
    @Tag("auth-core.AC-09")
    @Tag("auth-core.AC-10")
    @Tag("auth-core.AV-14")
    @Tag("auth-core.AV-16")
    @DisplayName("POST /login → 200; senha errada → 401 com mensagem única")
    void login() throws Exception {
        String email = novoEmail();
        String ip = novoIp();
        register(email, ip);

        mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email));

        mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"senha-errada-99\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @Tag("auth-core.AC-12")
    @Tag("auth-core.AV-20")
    @DisplayName("11ª tentativa de login no mesmo IP → 429 RATE_LIMITED")
    void loginRateLimit() throws Exception {
        String ip = novoIp();
        String body = "{\"email\":\"" + novoEmail() + "\",\"password\":\"senha1234\"}";

        for (int tentativa = 0; tentativa < 10; tentativa++) {
            mvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(header().string("Retry-After", matchesPattern("\\d+")));
    }

    @Test
    @Tag("auth-core.AC-13")
    @Tag("auth-core.AC-14")
    @Tag("auth-core.AV-23")
    @DisplayName("POST /refresh rotaciona; reutilizar o token antigo → 401")
    void refreshRotacao() throws Exception {
        String ip = novoIp();
        AuthResponse registered = register(novoEmail(), ip);

        MvcResult result = mvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        AuthResponse refreshed = objectMapper.readValue(
                result.getResponse().getContentAsString(), AuthResponse.class);

        assertThat(refreshed.refreshToken())
                .isNotEqualTo(registered.refreshToken());

        mvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @Tag("auth-core.AC-17")
    @Tag("auth-core.AV-33")
    @DisplayName("POST /logout exige Bearer, devolve 204 e invalida o refresh token")
    void logout() throws Exception {
        String ip = novoIp();
        AuthResponse registered = register(novoEmail(), ip);

        // sem access token → 401 (rota autenticada)
        mvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + registered.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isNoContent());

        // refresh token revogado → 401
        mvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    @Tag("auth-core.AC-20")
    @Tag("auth-core.AV-41")
    @DisplayName("GET /me sem token → 401 UNAUTHORIZED")
    void meSemToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }
}
