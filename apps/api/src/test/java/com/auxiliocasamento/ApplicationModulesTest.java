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

    @Test
    @Tag("tasks-core.AC-09")
    @Tag("tasks-core.AV-09")
    @DisplayName("com tasks, a verificação passa e events não depende de tasks")
    void verificationWithTasks() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule tasks = modules.getModuleByName("tasks").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("tasks")).isFalse();
        assertThat(tasks.getDependencies(modules).containsModuleNamed("events")).isTrue();
    }

    @Test
    @Tag("tasks-dashboard.AC-03")
    @Tag("tasks-dashboard.AV-03")
    @DisplayName("com as portas de tarefas implementadas, a verificação passa e events não depende de tasks")
    void verificationWithTaskDashboardPorts() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule tasks = modules.getModuleByName("tasks").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("tasks")).isFalse();
        assertThat(tasks.getDependencies(modules).containsModuleNamed("events")).isTrue();
    }

    @Test
    @Tag("events-dashboard.AC-03")
    @Tag("events-dashboard.AV-04")
    @DisplayName("com as portas do dashboard, a verificação passa sem ciclo events ↔ guests")
    void dashboardPortsHaveNoCycle() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule guests = modules.getModuleByName("guests").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("guests"))
                .isFalse();
        assertThat(guests.getDependencies(modules).containsModuleNamed("events"))
                .isTrue();
    }

    @Test
    @Tag("budget-core.AC-11")
    @Tag("budget-core.AV-10")
    @DisplayName("com budget, a verificação passa e events não depende de budget")
    void verificationWithBudget() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule budget = modules.getModuleByName("budget").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("budget"))
                .isFalse();
        assertThat(budget.getDependencies(modules).containsModuleNamed("events"))
                .isTrue();
    }

    @Test
    @Tag("guests-io-metrics.AC-05")
    @Tag("guests-io-metrics.AV-05")
    @DisplayName("com GuestPublicApi, a verificação passa e events segue sem depender de guests")
    void verificationWithGuestPublicApi() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule guests = modules.getModuleByName("guests").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("guests"))
                .isFalse();
        assertThat(guests.getDependencies(modules).containsModuleNamed("events"))
                .isTrue();
    }

    @Test
    @Tag("guests-rsvp.AC-06")
    @Tag("guests-rsvp.AV-08")
    @DisplayName("com rate limiting em shared, a verificação passa e shared não depende de módulos de negócio")
    void sharedHasNoBusinessDependencies() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule shared = modules.getModuleByName("shared").orElseThrow();
        assertThat(shared.getDependencies(modules).containsModuleNamed("auth")).isFalse();
        assertThat(shared.getDependencies(modules).containsModuleNamed("guests"))
                .isFalse();
    }

    @Test
    @Tag("guests-core.AC-08")
    @Tag("guests-core.AV-12")
    @DisplayName("com guests, a verificação passa: guests depende de events, e events não depende de guests")
    void verificationWithGuests() {
        ApplicationModules modules = ApplicationModules.of(AuxilioCasamentoApplication.class);
        modules.verify();

        ApplicationModule events = modules.getModuleByName("events").orElseThrow();
        ApplicationModule guests = modules.getModuleByName("guests").orElseThrow();
        assertThat(events.getDependencies(modules).containsModuleNamed("guests"))
                .isFalse();
        assertThat(guests.getDependencies(modules).containsModuleNamed("events"))
                .isTrue();
    }
}
