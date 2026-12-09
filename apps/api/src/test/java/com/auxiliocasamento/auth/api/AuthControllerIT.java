package com.auxiliocasamento.auth.api;

import com.auxiliocasamento.auth.domain.RefreshTokenRepository;
import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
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
 * contador de rate limit no Redis. O relógio fica fixo para que a janela do
 * rate limit não vire no meio de um teste de limite.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerIT {

    /** Relógio parado: a janela fixa do rate limit é a mesma durante toda a classe. */
    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.now(), ZoneOffset.UTC);
        }
    }

    private static final String PASSWORD = "senha-secreta-1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    private static String newEmail() {
        return "ctrl-" + UUID.randomUUID() + "@example.com";
    }

    /** IP único por teste: o rate limit de login é por IP (spec §5 /login). */
    private static String newIp() {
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
    void registerAndMe() throws Exception {
        String email = newEmail();
        String ip = newIp();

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
    void duplicateRegister() throws Exception {
        String email = newEmail();
        register(email, newIp());

        mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_IN_USE"));
    }

    @Test
    @Tag("auth-core.AC-07")
    @Tag("auth-core.AV-11")
    @DisplayName("POST /register com dados inválidos → 422 VALIDATION_ERROR com os campos")
    void invalidRegister() throws Exception {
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
        String ip = newIp();

        for (int attempt = 0; attempt < 5; attempt++) {
            mvc.perform(post("/api/v1/auth/register")
                            .header("X-Forwarded-For", ip)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerBody(newEmail())))
                    .andExpect(status().isCreated());
        }

        mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(newEmail())))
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
        String email = newEmail();
        String ip = newIp();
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
        String ip = newIp();
        String body = "{\"email\":\"" + newEmail() + "\",\"password\":\"senha1234\"}";

        for (int attempt = 0; attempt < 10; attempt++) {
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
    @Tag("auth-inactive-account.AC-05")
    @DisplayName("POST /refresh rotaciona; reutilizar o token antigo → 401")
    void refreshRotation() throws Exception {
        String ip = newIp();
        AuthResponse registered = register(newEmail(), ip);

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
        String ip = newIp();
        AuthResponse registered = register(newEmail(), ip);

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
    void meWithoutToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    // ------------------------------------------- feature auth-inactive-account

    /** Não há endpoint que muda o status: o teste altera direto no banco. */
    private void setStatus(String email, String status) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setStatus(status);
        userRepository.save(user);
    }

    private JsonNode loginResponse(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    @Tag("auth-inactive-account.AC-01")
    @Tag("auth-inactive-account.AV-01")
    @Tag("auth-inactive-account.AV-02")
    @DisplayName("login com a senha correta de conta SUSPENDED/DELETED → 401 INVALID_CREDENTIALS, mesma mensagem da senha errada")
    void loginInactiveAccountDoesNotAuthenticate() throws Exception {
        for (String status : List.of("SUSPENDED", "DELETED")) {
            String email = newEmail();
            register(email, newIp());
            setStatus(email, status);

            JsonNode inactive = loginResponse(email, PASSWORD);
            JsonNode wrongPassword = loginResponse(email, "senha-errada-99");

            assertThat(inactive.get("error").get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
            assertThat(inactive.has("accessToken")).isFalse();
            assertThat(inactive.get("error").get("message").asText())
                    .isEqualTo(wrongPassword.get("error").get("message").asText());
        }
    }

    @Test
    @Tag("auth-inactive-account.AC-02")
    @Tag("auth-inactive-account.AV-03")
    @DisplayName("refresh de conta SUSPENDED → 401 INVALID_REFRESH_TOKEN e nenhum token novo persistido")
    void refreshBlockedForSuspendedAccount() throws Exception {
        assertRefreshBlockedForInactiveAccount("SUSPENDED");
    }

    @Test
    @Tag("auth-inactive-account.AC-02")
    @Tag("auth-inactive-account.AV-04")
    @DisplayName("refresh de conta DELETED → 401 INVALID_REFRESH_TOKEN e nenhum token novo persistido")
    void refreshBlockedForDeletedAccount() throws Exception {
        assertRefreshBlockedForInactiveAccount("DELETED");
    }

    private void assertRefreshBlockedForInactiveAccount(String status) throws Exception {
        String email = newEmail();
        AuthResponse registered = register(email, newIp());
        UUID userId = registered.user().id();
        long tokensBefore = refreshTokenRepository.countByUserId(userId);
        setStatus(email, status);

        mvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        assertThat(refreshTokenRepository.countByUserId(userId)).isEqualTo(tokensBefore);
    }

    @Test
    @Tag("auth-inactive-account.AC-03")
    @Tag("auth-inactive-account.AV-05")
    @DisplayName("/auth/me com access token válido de conta SUSPENDED → 401 INVALID_TOKEN")
    void meBlockedForSuspendedAccount() throws Exception {
        assertMeBlockedForInactiveAccount("SUSPENDED");
    }

    @Test
    @Tag("auth-inactive-account.AC-03")
    @Tag("auth-inactive-account.AV-06")
    @DisplayName("/auth/me com access token válido de conta DELETED → 401 INVALID_TOKEN")
    void meBlockedForDeletedAccount() throws Exception {
        assertMeBlockedForInactiveAccount("DELETED");
    }

    private void assertMeBlockedForInactiveAccount(String status) throws Exception {
        String email = newEmail();
        AuthResponse registered = register(email, newIp());
        setStatus(email, status);

        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + registered.accessToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    @Tag("auth-inactive-account.AC-04")
    @Tag("auth-inactive-account.AV-07")
    @DisplayName("access token emitido antes da conta ficar inativa continua valendo: logout → 204")
    void accessTokenIssuedBeforeSuspensionStillValidForLogout() throws Exception {
        String email = newEmail();
        AuthResponse registered = register(email, newIp());
        setStatus(email, "SUSPENDED");

        mvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + registered.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @Tag("auth-inactive-account.AC-05")
    @Tag("auth-inactive-account.AV-08")
    @DisplayName("conta ACTIVE: /auth/me 200 e refresh 200 com refresh token rotacionado")
    void activeAccountFlowStillWorks() throws Exception {
        String email = newEmail();
        AuthResponse registered = register(email, newIp());

        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + registered.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").exists())
                .andExpect(jsonPath("$.email").value(email));

        MvcResult result = mvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + registered.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        AuthResponse refreshed = objectMapper.readValue(
                result.getResponse().getContentAsString(), AuthResponse.class);
        assertThat(refreshed.refreshToken()).isNotEqualTo(registered.refreshToken());
    }
}
