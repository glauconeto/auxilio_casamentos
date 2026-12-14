package com.auxiliocasamento.auth.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
import org.springframework.test.web.servlet.ResultMatcher;

/** Forjar {@code X-Forwarded-For} em conexão direta não escapa do limite de login. */
@SpringBootTest
@AutoConfigureMockMvc
class ClientIpRateLimitIT {

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.now(), ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;

    @Test
    @Tag("rate-limit-proxy.AC-05")
    @Tag("rate-limit-proxy.AV-07")
    @DisplayName("11ª tentativa com X-Forwarded-For diferente a cada vez → 429")
    void rotatingForwardedForDoesNotBypassTheLimit() throws Exception {
        // Endereço fora da lista de confiáveis, novo a cada execução para não herdar contador
        String peer =
                "2001:db8::" + Integer.toHexString(ThreadLocalRandom.current().nextInt(1, 0x10000));
        String body = "{\"email\":\"ip-" + UUID.randomUUID() + "@example.com\",\"password\":\"senha1234\"}";

        for (int attempt = 0; attempt < 10; attempt++) {
            attemptLogin(peer, "198.51.100." + attempt, body, status().isUnauthorized());
        }

        attemptLogin(peer, "198.51.100.200", body, status().isTooManyRequests());
    }

    private void attemptLogin(String peer, String forged, String body, ResultMatcher expected) throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(peer);
                            return request;
                        })
                        .header("X-Forwarded-For", forged)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(expected);
    }
}
