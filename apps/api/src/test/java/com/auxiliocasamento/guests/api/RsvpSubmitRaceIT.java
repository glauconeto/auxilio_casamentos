package com.auxiliocasamento.guests.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Primeira resposta de RSVP enviada mais de uma vez ao mesmo tempo (duplo clique), contra o
 * Postgres do Docker Compose: o upsert (spec guests.md §5, regra 2) vale também entre requisições
 * simultâneas.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RsvpSubmitRaceIT {

    private static final int CONCURRENT_SUBMISSIONS = 6;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String field(MvcResult result, String name) throws Exception {
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get(name)
                .asText();
    }

    /** Cria conta, evento e convidado, e devolve o token do link de RSVP. */
    private String newRsvpToken() throws Exception {
        String email = "rsvp-race-" + UUID.randomUUID() + "@example.com";
        String accessToken = field(
                mvc.perform(post("/api/v1/auth/register")
                                .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email
                                        + "\",\"name\":\"Ana\",\"password\":\"senha-secreta-1\"}"))
                        .andReturn(),
                "accessToken");
        String eventId = field(
                mvc.perform(post("/api/v1/events")
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Casamento\"}"))
                        .andReturn(),
                "id");
        String guestId = field(
                mvc.perform(post("/api/v1/events/" + eventId + "/guests")
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Convidado\",\"companionsAllowed\":1}"))
                        .andReturn(),
                "id");
        return field(
                mvc.perform(post("/api/v1/guests/" + guestId + "/invite")
                                .header("Authorization", "Bearer " + accessToken))
                        .andReturn(),
                "token");
    }

    @Test
    @Tag("guests-rsvp.AC-03")
    @DisplayName("primeiras submissões simultâneas respondem 200 e gravam uma única resposta")
    void concurrentFirstSubmissionsUpsertASingleAnswer() throws Exception {
        String token = newRsvpToken();
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_SUBMISSIONS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> submissions = new ArrayList<>();
        try {
            for (int i = 0; i < CONCURRENT_SUBMISSIONS; i++) {
                submissions.add(pool.submit(() -> {
                    start.await();
                    // IP próprio por requisição: o limite de 5 por minuto não entra no caso
                    return mvc.perform(post("/api/v1/rsvp/" + token)
                                    .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"attending\":true,\"companionsCount\":1}"))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> submission : submissions) {
                statuses.add(submission.get(30, TimeUnit.SECONDS));
            }

            assertThat(statuses).hasSize(CONCURRENT_SUBMISSIONS).containsOnly(200);
            Integer answers = jdbc.queryForObject(
                    "SELECT count(*) FROM guest_rsvps r JOIN guests g ON g.id = r.guest_id WHERE g.rsvp_token = ?",
                    Integer.class,
                    token);
            assertThat(answers).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
