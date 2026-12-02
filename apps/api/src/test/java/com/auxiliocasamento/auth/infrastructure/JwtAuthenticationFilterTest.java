package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.auth.api.AuthenticatedUser;
import com.auxiliocasamento.auth.application.JwtService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "dev-only-jwt-secret-not-for-production-0123456789";

    private final JwtService jwtService = new JwtService(SECRET, 15);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);
    private final UUID userId = UUID.randomUUID();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("token válido autentica durante a cadeia e limpa o contexto ao fim da requisição")
    void tokenValido() throws Exception {
        MockHttpServletRequest request = bearer(jwtService.generateAccessToken(userId));
        AtomicReference<Authentication> duringChain = new AtomicReference<>();

        FilterChain chain = (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNotNull();
        assertThat(duringChain.get().getPrincipal())
                .isEqualTo(new AuthenticatedUser(userId));
        assertThat(request.getAttribute("userId")).isEqualTo(userId.toString());
        // stateless: nada pode sobrar para a próxima requisição do thread
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("sem header Authorization segue sem autenticação")
    void semHeader() throws Exception {
        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("header que não é Bearer é ignorado")
    void headerNaoBearer() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic dXN1YXJpbzpwYXNz");

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE)).isNull();
    }

    @Test
    @DisplayName("token inválido não autentica e registra o motivo para o 401")
    void tokenInvalido() throws Exception {
        MockHttpServletRequest request = bearer("token-lixo");

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Access token inválido ou expirado");
    }

    @Test
    @DisplayName("token de outro segredo (assinatura inválida) é rejeitado")
    void tokenDeOutroSigner() throws Exception {
        JwtService attacker = new JwtService(SECRET + "-outro", 15);
        MockHttpServletRequest request = bearer(attacker.generateAccessToken(userId));

        AtomicReference<Authentication> duringChain = new AtomicReference<>();
        FilterChain chain = (req, res) -> duringChain.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(duringChain.get()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE)).isNotNull();
    }

    private static MockHttpServletRequest bearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }
}
