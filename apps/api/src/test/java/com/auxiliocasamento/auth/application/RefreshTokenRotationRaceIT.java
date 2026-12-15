package com.auxiliocasamento.auth.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.auth.domain.RefreshTokenRepository;
import com.auxiliocasamento.users.domain.User;
import com.auxiliocasamento.users.domain.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Rotação concorrente do mesmo refresh token, contra o Postgres do Docker Compose.
 *
 * <p>Sem {@code @Transactional}: a corrida só existe entre transações que comitam de verdade. A
 * conta criada é removida ao fim, e os tokens dela saem em cascata.
 */
@SpringBootTest
class RefreshTokenRotationRaceIT {

    private static final int CONCURRENT_ROTATIONS = 8;

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private RefreshTokenRepository repository;

    @Autowired
    private UserRepository users;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = users.save(
                        new User("race-" + UUID.randomUUID() + "@example.com", "Corrida IT", "$2a$12$hash-de-teste"))
                .getId();
    }

    @AfterEach
    void tearDown() {
        users.deleteById(userId);
    }

    @Test
    @Tag("auth-core.AC-14")
    @DisplayName("rotações simultâneas do mesmo token: só uma vence e as demais são recusadas")
    void concurrentRotationsOfTheSameTokenYieldASingleSuccessor() throws Exception {
        String token = service.issue(userId, null, null).token();
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_ROTATIONS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> attempts = new ArrayList<>();
        try {
            for (int i = 0; i < CONCURRENT_ROTATIONS; i++) {
                attempts.add(pool.submit(() -> {
                    start.await();
                    try {
                        service.rotate(token, null, null);
                        return true;
                    } catch (InvalidRefreshTokenException refused) {
                        return false;
                    }
                }));
            }
            start.countDown();

            int rotated = 0;
            for (Future<Boolean> attempt : attempts) {
                if (attempt.get(30, TimeUnit.SECONDS)) {
                    rotated++;
                }
            }

            assertThat(rotated).isEqualTo(1);
            // o token apresentado fica revogado e existe um único sucessor válido
            assertThat(repository.countByUserId(userId)).isEqualTo(2);
            assertThat(repository.findByUserIdAndRevokedAtIsNull(userId)).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
