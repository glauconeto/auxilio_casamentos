package com.auxiliocasamento.shared.web;

import jakarta.servlet.http.HttpServletRequest;

/** IP do cliente para rate limiting (spec {@code auth.md} §5 e {@code api.md} §8). */
public final class ClientIpResolver {

    private ClientIpResolver() {}

    /** Primeiro endereço de {@code X-Forwarded-For}, senão {@code X-Real-IP}, senão o remoto. */
    public static String resolve(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
