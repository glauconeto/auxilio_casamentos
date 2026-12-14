package com.auxiliocasamento.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {

    private static final String PROXY = "10.0.0.5";
    private static final String CLIENT = "203.0.113.7";
    private static final String FORGED = "198.51.100.1";

    private final ClientIpResolver resolver = new ClientIpResolver(List.of("10.0.0.0/24", "2001:db8::1"));

    private static MockHttpServletRequest from(String remote) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remote);
        return request;
    }

    @Test
    @Tag("rate-limit-proxy.AC-01")
    @Tag("rate-limit-proxy.AV-01")
    @DisplayName("conexão direta: headers ignorados")
    void ignoresHeadersFromUntrustedPeer() {
        MockHttpServletRequest request = from(CLIENT);
        request.addHeader("X-Forwarded-For", FORGED);
        request.addHeader("X-Real-IP", FORGED);

        assertThat(resolver.resolve(request)).isEqualTo(CLIENT);
        assertThat(new ClientIpResolver(List.of()).resolve(request)).isEqualTo(CLIENT);
        assertThat(new ClientIpResolver(List.of("")).resolve(request)).isEqualTo(CLIENT);
    }

    @Test
    @Tag("rate-limit-proxy.AC-02")
    @Tag("rate-limit-proxy.AV-02")
    @DisplayName("via proxy: vale o primeiro não confiável da direita para a esquerda")
    void readsChainFromTheRight() {
        MockHttpServletRequest request = from(PROXY);
        request.addHeader("X-Forwarded-For", FORGED + ", " + CLIENT + ", 10.0.0.9");

        assertThat(resolver.resolve(request)).isEqualTo(CLIENT);
    }

    @Test
    @Tag("rate-limit-proxy.AC-02")
    @Tag("rate-limit-proxy.AV-03")
    @DisplayName("linha acrescentada pelo proxy vence a enviada pelo cliente")
    void readsEveryHeaderLine() {
        MockHttpServletRequest request = from("2001:db8::1");
        request.addHeader("X-Forwarded-For", FORGED);
        request.addHeader("X-Forwarded-For", CLIENT);

        assertThat(resolver.resolve(request)).isEqualTo(CLIENT);
    }

    @Test
    @Tag("rate-limit-proxy.AC-03")
    @Tag("rate-limit-proxy.AV-04")
    @DisplayName("via proxy sem X-Forwarded-For: X-Real-IP, senão o remoto")
    void fallsBackToRealIpThenRemote() {
        MockHttpServletRequest request = from(PROXY);
        assertThat(resolver.resolve(request)).isEqualTo(PROXY);

        request.addHeader("X-Real-IP", " " + CLIENT + " ");
        assertThat(resolver.resolve(request)).isEqualTo(CLIENT);
    }

    @Test
    @Tag("rate-limit-proxy.AC-03")
    @Tag("rate-limit-proxy.AV-05")
    @DisplayName("cadeia toda confiável: o primeiro da lista")
    void allTrustedChainUsesTheOrigin() {
        MockHttpServletRequest request = from(PROXY);
        request.addHeader("X-Forwarded-For", "10.0.0.8, 10.0.0.9");

        assertThat(resolver.resolve(request)).isEqualTo("10.0.0.8");
    }

    @Test
    @Tag("rate-limit-proxy.AC-04")
    @Tag("rate-limit-proxy.AV-06")
    @DisplayName("lista com entrada inválida não sobe")
    void rejectsInvalidProxyEntry() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ClientIpResolver(List.of("proxy.local")));
    }
}
