package com.auxiliocasamento.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

/**
 * IP do cliente para rate limiting (spec {@code auth.md} §5 e {@code api.md} §8).
 *
 * <p>{@code X-Forwarded-For} e {@code X-Real-IP} são escritos por quem envia a requisição, então só
 * valem quando a conexão vem de um proxy listado em {@code app.security.trusted-proxies} (IPs ou
 * faixas CIDR). Sem lista, vale o endereço da conexão. O proxy confiável precisa acrescentar ou
 * sobrescrever {@code X-Forwarded-For}.
 */
@Component
public class ClientIpResolver {

    private static final Pattern IPV4 =
            Pattern.compile("((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F]*:[0-9a-fA-F:.]*");

    private final List<IpAddressMatcher> trustedProxies;

    public ClientIpResolver(@Value("${app.security.trusted-proxies:}") List<String> trustedProxies) {
        // Entrada que não é IP nem CIDR derruba a subida da aplicação
        this.trustedProxies = trustedProxies.stream()
                .map(String::trim)
                .filter(entry -> !entry.isEmpty())
                .map(IpAddressMatcher::new)
                .toList();
    }

    /**
     * Endereço da conexão; se ela vier de um proxy confiável, o primeiro endereço não confiável de
     * {@code X-Forwarded-For} lido da direita para a esquerda, senão {@code X-Real-IP}.
     */
    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (!isTrusted(remote)) {
            return remote;
        }
        List<String> chain = forwardedChain(request);
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (!isTrusted(chain.get(i))) {
                return chain.get(i);
            }
        }
        if (!chain.isEmpty()) {
            return chain.get(0);
        }
        String realIp = request.getHeader("X-Real-IP");
        return realIp == null || realIp.isBlank() ? remote : realIp.trim();
    }

    /** Todas as linhas de {@code X-Forwarded-For}: há proxy que acrescenta uma linha nova. */
    private static List<String> forwardedChain(HttpServletRequest request) {
        return Collections.list(request.getHeaders("X-Forwarded-For")).stream()
                .flatMap(line -> Arrays.stream(line.split(",")))
                .map(String::trim)
                .filter(address -> !address.isEmpty())
                .toList();
    }

    private boolean isTrusted(String address) {
        // Só literais de IP chegam ao matcher, para um header não provocar consulta de DNS
        if (address == null
                || !(IPV4.matcher(address).matches() || IPV6.matcher(address).matches())) {
            return false;
        }
        try {
            return trustedProxies.stream().anyMatch(proxy -> proxy.matches(address));
        } catch (IllegalArgumentException invalidLiteral) {
            return false;
        }
    }
}
