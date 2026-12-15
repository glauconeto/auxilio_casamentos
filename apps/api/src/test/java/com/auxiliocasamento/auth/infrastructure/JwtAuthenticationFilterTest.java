package com.auxiliocasamento.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.auth.application.JwtService;
import com.auxiliocasamento.shared.security.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "test-only-jwt-secret-for-the-junit-suite-0123456789";

    private final JwtService jwtService = new JwtService(SECRET, 15);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);
    private final UUID userId = UUID.randomUUID();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @Tag("auth-core.AC-27")
    @Tag("auth-core.AV-54")
    @DisplayName("token válido autentica durante a cadeia e limpa o contexto ao fim da requisição")
    void validToken() throws Exception {
        MockHttpServletRequest request = bearer(jwtService.generateAccessToken(userId));
        AtomicReference<Authentication> duringChain = new AtomicReference<>();

        FilterChain chain =
                (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNotNull();
        assertThat(duringChain.get().getPrincipal()).isEqualTo(new AuthenticatedUser(userId));
        assertThat(request.getAttribute("userId")).isEqualTo(userId.toString());
        // stateless: nada pode sobrar para a próxima requisição do thread
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @Tag("auth-core.AC-28")
    @Tag("auth-core.AV-55")
    @DisplayName("sem header Authorization segue sem autenticação")
    void noAuthorizationHeader() throws Exception {
        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain =
                (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @Tag("auth-core.AC-28")
    @Tag("auth-core.AV-56")
    @DisplayName("header que não é Bearer é ignorado")
    void nonBearerHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic dXN1YXJpbzpwYXNz");

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain =
                (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isNull();
    }

    @Test
    @Tag("auth-core.AC-26")
    @Tag("auth-core.AV-51")
    @DisplayName("token inválido não autentica e registra o motivo para o 401")
    void invalidToken() throws Exception {
        MockHttpServletRequest request = bearer("token-lixo");

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain =
                (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Access token inválido ou expirado");
    }

    @Test
    @Tag("auth-core.AC-26")
    @Tag("auth-core.AV-52")
    @DisplayName("token de outro segredo (assinatura inválida) é rejeitado")
    void tokenFromOtherSigner() throws Exception {
        JwtService attacker = new JwtService(SECRET + "-outro", 15);
        MockHttpServletRequest request = bearer(attacker.generateAccessToken(userId));

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain =
                (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isNotNull();
    }

    private static MockHttpServletRequest bearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
