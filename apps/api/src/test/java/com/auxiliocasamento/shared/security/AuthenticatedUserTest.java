package com.auxiliocasamento.shared.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Principal no `shared` (spec `shared.md` §13, ADR-007): local do tipo e
 * leitura do usuário corrente com e sem autenticação no contexto.
 */
class AuthenticatedUserTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Tag("shared-authenticated-user.AC-01")
    @Tag("shared-authenticated-user.AV-01")
    @DisplayName("tipo declarado em shared/security; auth não declara AuthenticatedUser")
    void declaredInShared() {
        assertThat(AuthenticatedUser.class.getPackageName())
                .isEqualTo("com.auxiliocasamento.shared.security");

        // varre todo o pacote do auth (inclui classes de teste) por um homônimo
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter((metadataReader, factory) -> true);
        Set<BeanDefinition> authTypes = scanner.findCandidateComponents("com.auxiliocasamento.auth");

        assertThat(authTypes)
                .extracting(BeanDefinition::getBeanClassName)
                .noneMatch(className -> className != null && className.endsWith(".AuthenticatedUser"));
    }

    @Test
    @Tag("shared-authenticated-user.AC-02")
    @Tag("shared-authenticated-user.AV-03")
    @DisplayName("sem autenticação no contexto, current() e currentUserId() lançam IllegalStateException")
    void withoutAuthentication() {
        assertThatThrownBy(AuthenticatedUser::current)
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(AuthenticatedUser::currentUserId)
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @Tag("shared-authenticated-user.AC-02")
    @DisplayName("com o principal no contexto, currentUserId() devolve o id do principal")
    void withAuthentication() {
        UUID id = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthenticatedUser(id), null, Set.of()));

        assertThat(AuthenticatedUser.currentUserId()).isEqualTo(id);
        assertThat(AuthenticatedUser.current()).isEqualTo(new AuthenticatedUser(id));
    }
}
