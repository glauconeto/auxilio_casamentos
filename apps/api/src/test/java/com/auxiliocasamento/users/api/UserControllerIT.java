package com.auxiliocasamento.users.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auxiliocasamento.auth.application.JwtService;
import com.auxiliocasamento.auth.dto.AuthResponse;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Contrato HTTP de {@code GET/PATCH/DELETE /api/v1/users/me} e persistência do
 * perfil (spec {@code users.md} §4, §5 e §7). Roda contra o ambiente do Docker
 * Compose (Postgres + Flyway) — AGENTS.md §5.
 *
 * <p>Cada caso usa um {@code X-Forwarded-For} próprio para isolar o contador de
 * rate limit do registro no Redis.
 */
@SpringBootTest
@AutoConfigureMockMvc
class UserControllerIT {

    private static final String PASSWORD = "senha-secreta-1";
    private static final String AVATAR = "https://exemplo.com/foto.png";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    // ---------------------------------------------------------------- helpers

    private static String newEmail() {
        return "up-" + UUID.randomUUID() + "@example.com";
    }

    private static String newIp() {
        return "ip-" + UUID.randomUUID();
    }

    private AuthResponse register(String email, String ip) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"name\":\"Ana Silva\",\"password\":\"" + PASSWORD
                                + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    private ResultActions getMe(String token) throws Exception {
        return mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token));
    }

    private ResultActions patchMe(String token, String body) throws Exception {
        return mvc.perform(patch("/api/v1/users/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private JsonNode getJson(String token) throws Exception {
        MvcResult result = getMe(token).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private User userFromDb(String email) {
        return userRepository.findByEmail(email).orElseThrow();
    }

    private static List<String> fieldNames(JsonNode json) {
        List<String> fieldNames = new ArrayList<>();
        json.fieldNames().forEachRemaining(fieldNames::add);
        return fieldNames;
    }

    // ------------------------------------------------------------------ testes

    @Test
    @Tag("users-profile.AC-01")
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-11")
    @Tag("users-profile.AV-26")
    @DisplayName("GET /users/me → 200 com exatamente os sete campos da conta do token")
    void getMeReturnsExactlyTheSevenAccountFields() throws Exception {
        String ip = newIp();
        String emailA = newEmail();
        String emailB = newEmail();
        AuthResponse tokenA = register(emailA, ip);
        AuthResponse tokenB = register(emailB, ip);

        JsonNode a = getJson(tokenA.accessToken());
        JsonNode b = getJson(tokenB.accessToken());

        assertThat(fieldNames(a))
                .containsExactlyInAnyOrder("id", "email", "name", "status", "emailVerified", "avatarUrl", "createdAt");
        assertThat(a.get("email").asText()).isEqualTo(emailA);
        assertThat(a.get("avatarUrl").isNull()).isTrue();
        assertThat(a.get("createdAt").asText()).endsWith("Z");
        assertThat(a.has("passwordHash")).isFalse();
        assertThat(a.get("id").asText()).isNotEqualTo(b.get("id").asText());
    }

    @Test
    @Tag("users-profile.AC-02")
    @Tag("users-profile.AV-10")
    @DisplayName("GET/PATCH sem token, malformado ou expirado → 401 UNAUTHORIZED no envelope")
    void missingMalformedOrExpiredTokenReturnsUnauthorized() throws Exception {
        String token = register(newEmail(), newIp()).accessToken();
        String expired = new JwtService(jwtSecret, 0).generateAccessToken(UUID.randomUUID());
        List<String> tokens = List.of("", "nao-e-um-jwt", expired);

        for (String t : tokens) {
            String authorization = t.isEmpty() ? null : "Bearer " + t;
            // sem header → "Autenticação necessária"; token presente e inválido →
            // "Access token inválido ou expirado" (spec shared.md §13, AC-03)
            String expectedMessage = t.isEmpty() ? "Autenticação necessária" : "Access token inválido ou expirado";

            ResultActions getWithoutToken = authorization == null
                    ? mvc.perform(get("/api/v1/users/me"))
                    : mvc.perform(get("/api/v1/users/me").header("Authorization", authorization));
            getWithoutToken
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                    .andExpect(jsonPath("$.error.message").value(expectedMessage));

            ResultActions patchWithoutToken = authorization == null
                    ? mvc.perform(patch("/api/v1/users/me")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Ana\"}"))
                    : mvc.perform(patch("/api/v1/users/me")
                            .header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Ana\"}"));
            patchWithoutToken
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
        // o token válido do caso continua servindo o perfil
        getMe(token).andExpect(status().isOk());
    }

    @Test
    @Tag("users-profile.AC-03")
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-02")
    @DisplayName("PATCH com name altera só o nome e preserva o avatar anterior")
    void patchNamePreservesAvatar() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());
        patchMe(token, "{\"name\":\"Ana\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR))
                .andExpect(jsonPath("$.email").value(email));

        getMe(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        assertThat(userFromDb(email).getAvatarUrl()).isEqualTo(AVATAR);
    }

    @Test
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-01")
    @DisplayName("PATCH com {} → 200 e nada muda (nome e avatar preservados)")
    void emptyPatchPreservesEverything() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        patchMe(token, "{\"name\":\"Ana\",\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());

        patchMe(token, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));

        assertThat(userFromDb(email).getName()).isEqualTo("Ana");
        assertThat(userFromDb(email).getAvatarUrl()).isEqualTo(AVATAR);
    }

    @Test
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-03")
    @DisplayName("PATCH com avatarUrl null remove o avatar da resposta e do banco")
    void nullAvatarUrlIsRemoved() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());

        patchMe(token, "{\"avatarUrl\":null}").andExpect(status().isOk());

        JsonNode profile = getJson(token);
        assertThat(profile.has("avatarUrl")).isTrue();
        assertThat(profile.get("avatarUrl").isNull()).isTrue();
        assertThat(profile.get("name").asText()).isEqualTo("Ana Silva");
        assertThat(userFromDb(email).getAvatarUrl()).isNull();
    }

    @Test
    @Tag("users-profile.AC-06")
    @Tag("users-profile.AC-08")
    @Tag("users-profile.AV-04")
    @Tag("users-profile.AV-18")
    @DisplayName("PATCH com URL https válida persiste e devolve no GET; 500 caracteres cabem")
    void validAvatarUrlPersists() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        getMe(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));

        String exactly500 = "https://exemplo.com/" + "a".repeat(480);
        assertThat(exactly500).hasSize(500);
        patchMe(token, "{\"avatarUrl\":\"" + exactly500 + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(exactly500));
        assertThat(userFromDb(email).getAvatarUrl()).isEqualTo(exactly500);
    }

    @Test
    @Tag("users-profile.AC-04")
    @Tag("users-profile.AC-05")
    @Tag("users-profile.AV-05")
    @DisplayName("PATCH com name null → 422 VALIDATION_ERROR no campo name e nada muda")
    void nullNameReturns422() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());

        patchMe(token, "{\"name\":null}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[?(@.field == 'name')]").isNotEmpty());

        getMe(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Silva"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        assertThat(userFromDb(email).getName()).isEqualTo("Ana Silva");
    }

    @Test
    @Tag("users-profile.AC-04")
    @Tag("users-profile.AV-06")
    @Tag("users-profile.AV-14")
    @Tag("users-profile.AV-27")
    @DisplayName("PATCH com name em branco, curto ou longo → 422; e name válido + avatar inválido → 422")
    void invalidNameReturns422() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());

        List<String> invalidBodies = List.of(
                "{\"name\":\"\"}",
                "{\"name\":\"a\"}",
                "{\"name\":\"  a  \"}",
                "{\"name\":\"" + "x".repeat(256) + "\"}");

        for (String body : invalidBodies) {
            patchMe(token, body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[?(@.field == 'name')]").isNotEmpty());
        }

        // name válido + avatar inválido no mesmo corpo: nem um nem o outro é aplicado (AV-27)
        patchMe(token, "{\"name\":\"Nome Novo\",\"avatarUrl\":\"http://exemplo.com/f.png\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.error.details[?(@.field == 'avatarUrl')]").isNotEmpty());

        getMe(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Silva"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        assertThat(userFromDb(email).getName()).isEqualTo("Ana Silva");
    }

    @Test
    @Tag("users-profile.AC-04")
    @Tag("users-profile.AV-13")
    @Tag("users-profile.AV-15")
    @DisplayName("PATCH apara os espaços do name antes de validar e persiste o valor aparado")
    void trimmedNamePersists() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        patchMe(token, "{\"name\":\"  Ana Silva  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana Silva"));
        getMe(token).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Ana Silva"));
        assertThat(userFromDb(email).getName()).isEqualTo("Ana Silva");

        patchMe(token, "{\"name\":\"  ab  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ab"));
        String name255 = "  " + "z".repeat(255) + "  ";
        patchMe(token, "{\"name\":\"" + name255 + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("z".repeat(255)));
        assertThat(userFromDb(email).getName()).hasSize(255);
    }

    @Test
    @Tag("users-profile.AC-06")
    @Tag("users-profile.AV-07")
    @Tag("users-profile.AV-08")
    @Tag("users-profile.AV-16")
    @Tag("users-profile.AV-17")
    @DisplayName("PATCH com avatarUrl http://, longa, vazia ou malformada → 422 e o avatar permanece")
    void invalidAvatarUrlReturns422() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        patchMe(token, "{\"avatarUrl\":\"" + AVATAR + "\"}").andExpect(status().isOk());

        List<String> invalidBodies = List.of(
                "{\"avatarUrl\":\"http://exemplo.com/f.png\"}", // AV-07
                "{\"avatarUrl\":\"https://exemplo.com/" + "b".repeat(481) + "\"}", // AV-08 (501)
                "{\"avatarUrl\":\"\"}", // AV-16
                "{\"avatarUrl\":\"https://\"}", // AV-17
                "{\"avatarUrl\":\"https:///foto.png\"}", // AV-17
                "{\"avatarUrl\":\"https://exemplo.com/a b.png\"}", // AV-17
                "{\"avatarUrl\":\"foto.png\"}"); // AV-17

        for (String body : invalidBodies) {
            patchMe(token, body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[?(@.field == 'avatarUrl')]")
                            .isNotEmpty());
        }

        getMe(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        assertThat(userFromDb(email).getAvatarUrl()).isEqualTo(AVATAR);
    }

    @Test
    @Tag("users-profile.AC-07")
    @Tag("users-profile.AV-09")
    @DisplayName("PATCH com email/password/passwordHash/status/emailVerified os ignora (200) e não altera a conta")
    void outOfContractFieldsAreIgnored() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        patchMe(
                        token,
                        "{\"email\":\"novo@example.com\",\"password\":\"outra-senha-99\","
                                + "\"passwordHash\":\"$2a$xyz\",\"status\":\"SUSPENDED\",\"emailVerified\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        // a senha original continua valendo e o status não mudou
        mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
        assertThat(userFromDb(email).getStatus()).isEqualTo("ACTIVE");
        assertThat(userFromDb(email).getEmail()).isEqualTo(email);
    }

    @Test
    @Tag("users-profile.AC-10")
    @Tag("users-profile.AV-19")
    @DisplayName("PATCH com JSON malformado → 400 MALFORMED_REQUEST e nada é alterado")
    void malformedJsonReturns400() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        patchMe(token, "{\"name\":")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));

        getMe(token).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Ana Silva"));
        assertThat(userFromDb(email).getName()).isEqualTo("Ana Silva");
    }

    @Test
    @Tag("users-profile.AC-11")
    @Tag("users-profile.AV-20")
    @DisplayName("GET e PATCH com token de identificador sem conta → 401 INVALID_TOKEN")
    void tokenOfUnknownAccountReturns401() throws Exception {
        String unknownAccountToken = jwtService.generateAccessToken(UUID.randomUUID());

        getMe(unknownAccountToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        patchMe(unknownAccountToken, "{\"name\":\"Ana\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    @Tag("users-profile.AC-12")
    @Tag("users-profile.AV-21")
    @DisplayName("Conta SUSPENDED e DELETED: GET/PATCH seguem 200 e o status não muda")
    void inactiveAccountIsAccepted() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        User suspended = userFromDb(email);
        suspended.setStatus("SUSPENDED");
        userRepository.save(suspended);

        getMe(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUSPENDED"));
        patchMe(token, "{\"name\":\"Nome Suspenso\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.name").value("Nome Suspenso"));
        assertThat(userFromDb(email).getStatus()).isEqualTo("SUSPENDED");

        User deleted = userFromDb(email);
        deleted.setStatus("DELETED");
        userRepository.save(deleted);

        getMe(token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DELETED"));
        patchMe(token, "{\"name\":\"Nome Deletado\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELETED"))
                .andExpect(jsonPath("$.name").value("Nome Deletado"));
        assertThat(userFromDb(email).getStatus()).isEqualTo("DELETED");
        assertThat(userFromDb(email).getName()).isEqualTo("Nome Deletado");
    }

    @Test
    @Tag("users-profile.AC-09")
    @Tag("users-profile.AV-12")
    @Tag("users-profile.AV-22")
    @DisplayName("updated_at avança só quando algum valor muda; repetição de valores o preserva")
    void updatedAtOnlyAdvancesWhenSomethingChanges() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        OffsetDateTime initial = userFromDb(email).getUpdatedAt();

        patchMe(token, "{\"name\":\"Nome Novo\"}").andExpect(status().isOk());
        OffsetDateTime afterChange = userFromDb(email).getUpdatedAt();
        assertThat(afterChange).isAfter(initial);

        patchMe(token, "{}").andExpect(status().isOk());
        assertThat(userFromDb(email).getUpdatedAt()).isEqualTo(afterChange);

        patchMe(token, "{\"name\":\"  Nome Novo  \"}").andExpect(status().isOk());
        assertThat(userFromDb(email).getUpdatedAt()).isEqualTo(afterChange);

        patchMe(token, "{\"name\":\"Nome Novo\",\"avatarUrl\":null}").andExpect(status().isOk());
        assertThat(userFromDb(email).getUpdatedAt()).isEqualTo(afterChange);
    }

    @Test
    @Tag("users-profile.AC-13")
    @Tag("users-profile.AV-23")
    @DisplayName("POST /register apara o name: \"  Maria  \" → 201 e o perfil mostra \"Maria\"")
    void registerTrimsName() throws Exception {
        String email = newEmail();
        AuthResponse registered = registerWithNameCreated(email, newIp(), "  Maria  ");

        getMe(registered.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Maria"));
        assertThat(userFromDb(email).getName()).isEqualTo("Maria");
    }

    @Test
    @Tag("users-profile.AC-13")
    @Tag("users-profile.AV-24")
    @Tag("users-profile.AV-25")
    @DisplayName("POST /register com name em branco, curto ou longo após o corte → 422 e nenhuma conta é criada")
    void registerWithInvalidNameReturns422() throws Exception {
        String ip = newIp();

        String shortName = newEmail();
        registerWithName(shortName, ip, "  a  ")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[?(@.field == 'name')]").isNotEmpty());

        String blankName = newEmail();
        registerWithName(blankName, ip, "     ")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.details[?(@.field == 'name')]").isNotEmpty());

        String longName = newEmail();
        registerWithName(longName, ip, "z".repeat(256))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.details[?(@.field == 'name')]").isNotEmpty());

        assertThat(userRepository.existsByEmail(shortName)).isFalse();
        assertThat(userRepository.existsByEmail(blankName)).isFalse();
        assertThat(userRepository.existsByEmail(longName)).isFalse();

        // 255 caracteres cercados de espaços: cabe após o corte
        String atLimit = newEmail();
        AuthResponse ok = registerWithNameCreated(atLimit, ip, "  " + "y".repeat(255) + "  ");
        getMe(ok.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("y".repeat(255)));
        assertThat(userFromDb(atLimit).getName()).hasSize(255);
    }

    private ResultActions registerWithName(String email, String ip, String name) throws Exception {
        return mvc.perform(post("/api/v1/auth/register")
                .header("X-Forwarded-For", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"name\":\"" + name + "\",\"password\":\"" + PASSWORD + "\"}"));
    }

    private AuthResponse registerWithNameCreated(String email, String ip, String name) throws Exception {
        MvcResult result = registerWithName(email, ip, name)
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    // --------------------------------------- feature users-account-deletion

    private ResultActions deleteMe(String token, String body) throws Exception {
        return mvc.perform(delete("/api/v1/users/me")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long refreshTokensOf(UUID userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE user_id = ?", Long.class, userId);
        return count == null ? 0 : count;
    }

    private void insertEventOwnedBy(UUID userId) {
        jdbcTemplate.update(
                "INSERT INTO events (id, owner_id, title) VALUES (uuid_generate_v4(), ?, 'Casamento')", userId);
    }

    @Test
    @Tag("users-account-deletion.AC-01")
    @Tag("users-account-deletion.AV-01")
    @DisplayName(
            "DELETE /users/me com a senha correta → 204; linha e refresh tokens somem; GET depois → 401 INVALID_TOKEN")
    void deleteAccountRemovesRowAndRefreshTokens() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        UUID userId = userFromDb(email).getId();
        assertThat(refreshTokensOf(userId)).isEqualTo(1);

        deleteMe(token, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isNoContent());

        assertThat(userRepository.existsByEmail(email)).isFalse();
        assertThat(refreshTokensOf(userId)).isZero();
        getMe(token)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    @Tag("users-account-deletion.AC-02")
    @Tag("users-account-deletion.AV-02")
    @DisplayName("DELETE /users/me com senha errada → 401 INVALID_CREDENTIALS; conta intacta e login segue")
    void deleteAccountWithWrongPasswordIs401() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        deleteMe(token, "{\"password\":\"senha-errada-99\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("Credenciais inválidas"));

        assertThat(userRepository.existsByEmail(email)).isTrue();
        mvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", newIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @Tag("users-account-deletion.AC-03")
    @Tag("users-account-deletion.AV-03")
    @DisplayName("DELETE /users/me sem header Authorization → 401 UNAUTHORIZED")
    void deleteAccountWithoutTokenIs401() throws Exception {
        mvc.perform(delete("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"qualquer-senha\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @Tag("users-account-deletion.AC-03")
    @Tag("users-account-deletion.AV-04")
    @DisplayName("DELETE /users/me com corpo {}, password vazio ou em branco → 422 no campo password; nada removido")
    void deleteAccountWithInvalidBodyIs422() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();

        for (String body : List.of("{}", "{\"password\":\"\"}", "{\"password\":\"   \"}")) {
            deleteMe(token, body)
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.error.details[?(@.field == 'password')]")
                            .isNotEmpty());
        }

        assertThat(userRepository.existsByEmail(email)).isTrue();
    }

    @Test
    @Tag("users-account-deletion.AC-05")
    @Tag("users-account-deletion.AV-06")
    @DisplayName("DELETE /users/me de titular de evento → 409 ACCOUNT_OWNS_EVENTS pela FK RESTRICT; nada removido")
    void deleteAccountOfEventOwnerIs409() throws Exception {
        String email = newEmail();
        String token = register(email, newIp()).accessToken();
        UUID userId = userFromDb(email).getId();
        insertEventOwnedBy(userId);

        deleteMe(token, "{\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_OWNS_EVENTS"));

        assertThat(userRepository.existsByEmail(email)).isTrue();
        assertThat(refreshTokensOf(userId)).isEqualTo(1);

        jdbcTemplate.update("DELETE FROM events WHERE owner_id = ?", userId);
    }

    @Test
    @Tag("users-account-deletion.AC-07")
    @Tag("users-account-deletion.AV-08")
    @DisplayName("FK events.owner_id em RESTRICT: remover users por SQL de um titular viola a FK; sem evento funciona")
    void ownerForeignKeyIsRestrict() throws Exception {
        String email = newEmail();
        register(email, newIp());
        UUID userId = userFromDb(email).getId();
        insertEventOwnedBy(userId);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId))
                .isInstanceOf(DataAccessException.class);

        jdbcTemplate.update("DELETE FROM events WHERE owner_id = ?", userId);
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        assertThat(userRepository.existsByEmail(email)).isFalse();
    }
}
