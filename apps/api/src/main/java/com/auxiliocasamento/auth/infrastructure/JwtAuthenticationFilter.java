package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.shared.security.AuthenticatedUser;
import com.auxiliocasamento.auth.application.InvalidTokenException;
import com.auxiliocasamento.auth.application.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Extrai o access token do header {@code Authorization: Bearer} e popula o
 * {@link SecurityContextHolder} com o {@link AuthenticatedUser}.
 *
 * <p>Regras:
 * <ul>
 *   <li>sem header ou token inválido/expirado → nada é autenticado; a requisição
 *       segue e o {@code AuthenticationEntryPoint} devolve 401 com o motivo
 *       (atributo {@link #AUTH_ERROR_ATTRIBUTE});</li>
 *   <li>stateless: o contexto é limpo ao fim de cada requisição, nada vira sessão;</li>
 *   <li>não há consulta ao banco — o papel (RBAC) vem do módulo {@code events}.</li>
 * </ul>
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Atributo da requisição com o motivo de falha (lido pelo entry point para a mensagem do 401). */
    public static final String AUTH_ERROR_ATTRIBUTE = "auth.error";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            authenticateIfPresent(request);
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticateIfPresent(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return;
        }
        String token = header.substring(7).trim();
        if (token.isEmpty()) {
            return;
        }
        try {
            UUID userId = jwtService.getUserId(token);
            AuthenticatedUser principal = new AuthenticatedUser(userId);
            var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            request.setAttribute("userId", userId.toString());
        } catch (InvalidTokenException ex) {
            // token apresentado mas inválido/expirado: não autentica e registra o motivo
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, "Access token inválido ou expirado");
        }
    }
}
