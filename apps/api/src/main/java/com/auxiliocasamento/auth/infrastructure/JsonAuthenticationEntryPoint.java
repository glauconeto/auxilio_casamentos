package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.shared.dto.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 401 em JSON no envelope padrão da API ({@code {error:{code,message,details}}}).
 *
 * <p>Se o {@link JwtAuthenticationFilter} registrou um motivo (token
 * apresentado mas inválido), ele vira a mensagem; caso contrário, a mensagem
 * genérica — sem revelar nada além disso (spec {@code auth.md} §6.8).
 */
@Component
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String GENERIC_MESSAGE = "Autenticação necessária";

    private final ObjectMapper objectMapper;

    public JsonAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        String reason = (String) request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
        write(
                response,
                HttpStatus.UNAUTHORIZED,
                ErrorResponse.of("UNAUTHORIZED", reason == null ? GENERIC_MESSAGE : reason));
    }

    private void write(HttpServletResponse response, HttpStatus status, ErrorResponse body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }
}
