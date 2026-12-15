package com.auxiliocasamento.shared.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auxiliocasamento.auth.application.JwtService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Entradas que o framework ou o banco recusavam com 500 (spec {@code shared.md} §2): parte ausente,
 * {@code Content-Type} não suportado e texto com o caractere nulo. Usa o Docker Compose para a
 * aplicação subir.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RequestErrorResponsesIT {

    private static final String CODE = "$.error.code";
    private static final String NUL = "\u0000";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbc;

    private String bearer() {
        return "Bearer " + jwtService.generateAccessToken(UUID.randomUUID());
    }

    private static String importRoute() {
        return "/api/v1/events/" + UUID.randomUUID() + "/guests/import";
    }

    @Test
    @Tag("input-error-responses.AC-01")
    @Tag("input-error-responses.AV-01")
    @DisplayName("importação sem a parte file → 400 MALFORMED_REQUEST")
    void multipartWithoutTheRequiredPart() throws Exception {
        MockMultipartFile other = new MockMultipartFile(
                "outro", "guests.csv", "text/csv", "name\nAna\n".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart(importRoute()).file(other).header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("MALFORMED_REQUEST"));
    }

    @Test
    @Tag("input-error-responses.AC-03")
    @Tag("input-error-responses.AV-03")
    @DisplayName("Content-Type que a rota não aceita → 415 UNSUPPORTED_MEDIA_TYPE")
    void unsupportedContentType() throws Exception {
        mvc.perform(post("/api/v1/events")
                        .header("Authorization", bearer())
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("Casamento"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath(CODE).value("UNSUPPORTED_MEDIA_TYPE"));

        mvc.perform(post(importRoute())
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath(CODE).value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    @Tag("input-error-responses.AC-04")
    @Tag("input-error-responses.AV-04")
    @DisplayName("caractere nulo no título do evento → 400 MALFORMED_REQUEST, não 401")
    void nullCharacterInJsonText() throws Exception {
        mvc.perform(post("/api/v1/events")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Casa\\u0000mento\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("MALFORMED_REQUEST"));
    }

    @Test
    @Tag("input-error-responses.AC-04")
    @Tag("input-error-responses.AV-05")
    @DisplayName("caractere nulo no nome do registro → 400 MALFORMED_REQUEST e nenhuma conta criada")
    void nullCharacterInRegistrationName() throws Exception {
        String email = "nul-" + UUID.randomUUID() + "@example.com";

        mvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email
                                + "\",\"name\":\"An\\u0000a\",\"password\":\"senha-secreta-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("MALFORMED_REQUEST"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email))
                .isZero();
    }

    @Test
    @Tag("input-error-responses.AC-05")
    @Tag("input-error-responses.AV-06")
    @DisplayName("caractere nulo em parâmetro de query ou de caminho → 400 MALFORMED_REQUEST")
    void nullCharacterInQueryOrPathParameter() throws Exception {
        mvc.perform(get("/api/v1/events/" + UUID.randomUUID() + "/guests")
                        .header("Authorization", bearer())
                        .param("search", "an" + NUL + "a"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("MALFORMED_REQUEST"));

        mvc.perform(get("/api/v1/rsvp/{token}", "abc" + NUL + "def"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath(CODE).value("MALFORMED_REQUEST"));
    }
}
