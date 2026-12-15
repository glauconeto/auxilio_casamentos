package com.auxiliocasamento.auth.infrastructure;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.auxiliocasamento.auth.application.JwtService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Acesso ao Actuator pela porta da API (spec {@code auth.md} §7): só o estado agregado do health é
 * servido; o resto é negado a qualquer chamador. Usa o Docker Compose para a aplicação subir.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ActuatorAccessIT {

    private static final List<String> CLOSED_ROUTES =
            List.of("/actuator", "/actuator/info", "/actuator/prometheus", "/actuator/health/db");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Test
    @Tag("actuator-access.AC-01")
    @Tag("actuator-access.AV-01")
    @DisplayName("health responde só o estado agregado, sem token e com token")
    void healthShowsOnlyTheAggregateStatus() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mvc.perform(get("/actuator/health").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    @Tag("actuator-access.AC-02")
    @Tag("actuator-access.AV-02")
    @DisplayName("sem token, as demais rotas do Actuator respondem 401 UNAUTHORIZED")
    void closedRoutesRequireAuthentication() throws Exception {
        for (String route : CLOSED_ROUTES) {
            mvc.perform(get(route))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    @Tag("actuator-access.AC-03")
    @Tag("actuator-access.AV-03")
    @DisplayName("com token válido, as demais rotas do Actuator respondem 403 FORBIDDEN")
    void closedRoutesAreDeniedToAuthenticatedAccounts() throws Exception {
        for (String route : CLOSED_ROUTES) {
            mvc.perform(get(route).header("Authorization", bearer()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"))
                    .andExpect(jsonPath("$.error.message").value("Acesso negado"));
        }
    }

    @Test
    @Tag("actuator-access.AC-04")
    @Tag("actuator-access.AV-04")
    @DisplayName("rota protegida da API continua atendendo com token válido")
    void apiRoutesKeepTheirAccess() throws Exception {
        mvc.perform(get("/api/v1/__test/whoami").header("Authorization", bearer()))
                .andExpect(status().isOk());
    }

    private String bearer() {
        return "Bearer " + jwtService.generateAccessToken(UUID.randomUUID());
    }
}
