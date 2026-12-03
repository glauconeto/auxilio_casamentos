package com.auxiliocasamento;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
}
