package com.auxiliocasamento.auth.infrastructure;

import com.auxiliocasamento.shared.security.AuthenticatedUser;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de teste para exercitar a cadeia de segurança (só em testes:
 * fica em {@code src/test} e entra no contexto via component scan).
 */
@RestController
public class WhoamiTestController {

    @GetMapping("/api/v1/__test/whoami")
    public ResponseEntity<Map<String, String>> whoami() {
        return ResponseEntity.ok(
                Map.of("userId", AuthenticatedUser.currentUserId().toString()));
    }
}
