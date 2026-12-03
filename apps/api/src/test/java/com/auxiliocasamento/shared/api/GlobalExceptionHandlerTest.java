package com.auxiliocasamento.shared.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.http.HttpStatus;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Mapeamento exceção → HTTP + envelope (spec {@code shared.md} §11).
 * Montado standalone para isolar o advice de toda a infraestrutura web.
 */
class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new DummyController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @RestController
    static class DummyController {

        record Payload(@NotBlank String name) {}

        @PostMapping("/api/v1/dummy")
        void create(@Valid @RequestBody Payload payload) {
        }

        @GetMapping("/api/v1/boom")
        void boom() {
            throw new IllegalStateException("estourou");
        }

        @GetMapping("/api/v1/api-ex")
        void apiException() {
            throw new FakeApiException();
        }
    }

    /** Exceção de domínio simulada — exercita o mapeamento genérico de ApiException. */
    static class FakeApiException extends ApiException {
        FakeApiException() {
            super(HttpStatus.CONFLICT, "FAKE_CONFLICT", "conflito de teste");
        }
    }

    @Test
    @Tag("auth-core.AC-31")
    @Tag("auth-core.AV-59")
    @DisplayName("validação de DTO → 422 VALIDATION_ERROR com details por campo")
    void validacao() throws Exception {
        mvc.perform(post("/api/v1/dummy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.message").value("Requisição inválida"))
                .andExpect(jsonPath("$.error.details[0].field").value("name"))
                .andExpect(jsonPath("$.error.details[0].message").isNotEmpty());
    }

    @Test
    @Tag("auth-core.AC-32")
    @Tag("auth-core.AV-60")
    @DisplayName("corpo ilegível → 400 MALFORMED_REQUEST")
    void corpoMalformado() throws Exception {
        mvc.perform(post("/api/v1/dummy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{isso nao e json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @Tag("auth-core.AC-33")
    @Tag("auth-core.AV-61")
    @DisplayName("método não suportado → 405 METHOD_NOT_ALLOWED")
    void metodoNaoSuportado() throws Exception {
        mvc.perform(get("/api/v1/dummy").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @Tag("auth-core.AC-34")
    @Tag("auth-core.AV-63")
    @DisplayName("erro não tratado → 500 INTERNAL_ERROR sem vazar a mensagem interna")
    void erroInterno() throws Exception {
        mvc.perform(get("/api/v1/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value("Erro interno"));
    }

    @Test
    @Tag("auth-core.AC-33")
    @Tag("auth-core.AV-62")
    @DisplayName("recurso inexistente → 404 NOT_FOUND")
    void naoEncontrado() throws Exception {
        mvc.perform(get("/api/v1/nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    @Tag("auth-core.AC-35")
    @Tag("auth-core.AV-64")
    @DisplayName("ApiException de domínio → status e code declarados na própria exceção")
    void excecaoDeDominio() throws Exception {
        mvc.perform(get("/api/v1/api-ex"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FAKE_CONFLICT"))
                .andExpect(jsonPath("$.error.message").value("conflito de teste"));
    }
}
