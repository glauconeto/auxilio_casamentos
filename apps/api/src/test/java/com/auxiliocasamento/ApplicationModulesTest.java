package com.auxiliocasamento;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Verifica o isolamento entre módulos (Spring Modulith): nenhum módulo
 * pode acessar internos de outro — apenas interfaces públicas/eventos.
 * Não precisa de contexto Spring nem de banco.
 */
class ApplicationModulesTest {

    @Test
    @Tag("auth-core.AC-36")
    @Tag("auth-core.AV-65")
    @DisplayName("módulos não têm dependências circulares nem acessos a internals")
    void verifyModules() {
        ApplicationModules.of(AuxilioCasamentoApplication.class).verify();
    }

    @Test
    @Tag("shared-authenticated-user.AC-04")
    @Tag("shared-authenticated-user.AV-06")
    @DisplayName("verificação passa e o users não depende do auth")
    void usersDoesNotDependOnAuth() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule users = modules.getModuleByName("users").orElseThrow();
        assertThat(users.getDependencies(modules).containsModuleNamed("auth")).isFalse();
    }

    @Test
    @Tag("users-profile.AC-14")
    @Tag("users-profile.AV-28")
    @DisplayName("com os endpoints de perfil, a verificação passa e o users segue sem depender do auth")
    void verificationWithProfileEndpoints() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule users = modules.getModuleByName("users").orElseThrow();
        assertThat(users.getDependencies(modules).containsModuleNamed("auth")).isFalse();
    }

    @Test
    @Tag("events-core.AC-19")
    @Tag("events-core.AV-28")
    @DisplayName("com o módulo events, a verificação passa e o users não depende do events")
    void usersDoesNotDependOnEvents() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule users = modules.getModuleByName("users").orElseThrow();
        assertThat(users.getDependencies(modules).containsModuleNamed("events")).isFalse();
    }

    @Test
    @Tag("events-members.AC-17")
    @Tag("events-members.AV-23")
    @DisplayName("com convites e membros, a verificação passa e o users segue sem depender do events")
    void verificationWithEventMembers() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule users = modules.getModuleByName("users").orElseThrow();
        assertThat(users.getDependencies(modules).containsModuleNamed("events")).isFalse();
    }
}
