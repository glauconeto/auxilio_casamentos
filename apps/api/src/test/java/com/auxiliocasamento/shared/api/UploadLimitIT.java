package com.auxiliocasamento.shared.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.auxiliocasamento.auth.application.JwtService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/**
 * Limite de tamanho do upload (spec {@code shared.md} §2 e {@code guests.md} §5). Sobe o servidor
 * HTTP de verdade: o limite é aplicado pelo contêiner de servlets, que o MockMvc não usa.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UploadLimitIT {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JwtService jwtService;

    @Test
    @Tag("input-error-responses.AC-02")
    @Tag("input-error-responses.AV-02")
    @DisplayName("CSV acima de 1 MB → 413 PAYLOAD_TOO_LARGE no envelope de erro")
    void fileOverTheLimit() {
        byte[] csv = ("name\n" + "Convidado de nome comprido\n".repeat(45_000)).getBytes(StandardCharsets.UTF_8);
        assertThat(csv.length).isGreaterThan(1024 * 1024);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(csv) {
            @Override
            public String getFilename() {
                return "guests.csv";
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(jwtService.generateAccessToken(UUID.randomUUID()));

        ResponseEntity<String> response = rest.postForEntity(
                "/api/v1/events/" + UUID.randomUUID() + "/guests/import",
                new HttpEntity<>(body, headers),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(response.getBody()).contains("\"code\":\"PAYLOAD_TOO_LARGE\"");
    }
}
