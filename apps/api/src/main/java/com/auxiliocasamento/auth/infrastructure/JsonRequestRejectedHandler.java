package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.shared.dto.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.stereotype.Component;

/**
 * Requisição recusada pelo firewall HTTP do Spring Security antes da cadeia de filtros, como a de
 * caminho com o caractere nulo (spec {@code shared.md} §2): 400 {@code MALFORMED_REQUEST} no
 * envelope padrão, em vez do 400 sem corpo do tratamento padrão.
 */
@Component
public class JsonRequestRejectedHandler implements RequestRejectedHandler {

    private final ObjectMapper objectMapper;

    public JsonRequestRejectedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, RequestRejectedException requestRejectedException)
            throws IOException {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ErrorResponse.of("MALFORMED_REQUEST", "Requisição inválida"));
    }
}
