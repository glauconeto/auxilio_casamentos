package com.auxiliocasamento.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Política do segredo do JWT (spec {@code auth.md} §6): sem valor padrão, e a aplicação não sobe
 * com o segredo ausente, de exemplo ou curto demais.
 */
class JwtSecretPolicyTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(JwtService.class)
            .withPropertyValues("app.jwt.access-ttl-minutes=15");

    @Test
    @Tag("jwt-secret-required.AC-01")
    @Tag("jwt-secret-required.AV-01")
    @DisplayName("o application.yml da aplicação só repassa JWT_SECRET, sem valor padrão")
    void mainConfigurationHasNoDefaultSecret() throws IOException {
        // classpath:application.yml é o da aplicação; o da suíte fica em classpath:config/
        PropertySource<?> main = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"))
                .get(0);

        assertThat(String.valueOf(main.getProperty("app.jwt.secret"))).isEqualTo("${JWT_SECRET:}");
    }

    @Test
    @Tag("jwt-secret-required.AC-01")
    @Tag("jwt-secret-required.AV-02")
    @DisplayName("sem segredo, ou com ele em branco, o contexto não sobe e o erro cita JWT_SECRET")
    void contextFailsWithoutSecret() {
        for (String blank : new String[] {"", "   "}) {
            runner.withPropertyValues("app.jwt.secret=" + blank)
                    .run(context -> assertThat(context)
                            .hasFailed()
                            .getFailure()
                            .rootCause()
                            .hasMessageContaining("JWT_SECRET"));
        }
    }

    @Test
    @Tag("jwt-secret-required.AC-02")
    @Tag("jwt-secret-required.AV-03")
    @DisplayName("com o valor de exemplo público o contexto não sobe, e o erro não reproduz o segredo")
    void contextFailsWithThePublicExampleSecret() {
        runner.withPropertyValues("app.jwt.secret=" + JwtService.PUBLIC_EXAMPLE_SECRET)
                .run(context -> assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("JWT_SECRET")
                        .hasMessageNotContaining(JwtService.PUBLIC_EXAMPLE_SECRET));
    }

    @Test
    @Tag("jwt-secret-required.AC-03")
    @Tag("jwt-secret-required.AV-04")
    @DisplayName("segredo de 31 bytes é recusado citando o mínimo de 32")
    void secretShorterThanTheMinimumIsRefused() {
        assertThatThrownBy(() -> new JwtService("a".repeat(31), 15))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
    }

    @Test
    @Tag("jwt-secret-required.AC-04")
    @Tag("jwt-secret-required.AV-05")
    @DisplayName("segredo de 32 bytes é aceito e o serviço valida o token que emite")
    void secretWithTheMinimumLengthIsAccepted() {
        JwtService service = new JwtService("k".repeat(32), 15);
        UUID userId = UUID.randomUUID();

        assertThat(service.getUserId(service.generateAccessToken(userId))).isEqualTo(userId);
    }
}
