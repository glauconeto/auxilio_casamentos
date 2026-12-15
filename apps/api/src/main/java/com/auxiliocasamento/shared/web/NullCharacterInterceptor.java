package com.auxiliocasamento.shared.web;

import com.auxiliocasamento.shared.api.MalformedRequestException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Recusa o caractere nulo em parâmetros de query e de formulário, antes de o handler rodar (spec
 * {@code shared.md} §2): 400 {@code MALFORMED_REQUEST}. Os corpos JSON são cobertos pelo
 * {@link NoNullCharacterStringDeserializer}. No caminho da URL não há o que tratar: o servidor
 * HTTP recusa a requisição com 400 antes de ela chegar à aplicação.
 */
public class NullCharacterInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        for (Map.Entry<String, String[]> parameter : request.getParameterMap().entrySet()) {
            for (String value : parameter.getValue()) {
                reject(value, parameter.getKey());
            }
        }
        return true;
    }

    private static void reject(String value, String name) {
        if (NullCharacters.in(value)) {
            // o nome também vem do cliente: só entra na mensagem se for texto limpo
            throw new MalformedRequestException(
                    NullCharacters.in(name) ? "Parâmetro inválido" : "Parâmetro inválido: " + name);
        }
    }
}
