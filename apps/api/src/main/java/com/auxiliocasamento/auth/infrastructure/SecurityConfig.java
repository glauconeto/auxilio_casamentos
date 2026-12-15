package com.auxiliocasamento.auth.infrastructure;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Cadeia de segurança da aplicação (spec {@code auth.md} §7).
 *
 * <ul>
 *   <li>stateless: sem sessão, sem CSRF, sem form login, sem basic;</li>
 *   <li>JWT via {@link JwtAuthenticationFilter} antes da autenticação padrão;</li>
 *   <li>401/403 em JSON no envelope {@code {error:{code,message,details}}};</li>
 *   <li>CORS com as origins de front-end configuradas por env {@code CORS_ALLOWED_ORIGINS}.</li>
 * </ul>
 *
 * <p>A validação de papel (RBAC) por evento é responsabilidade do módulo
 * {@code events} — nada de roles no token.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JsonAuthenticationEntryPoint authenticationEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            JsonAuthenticationEntryPoint authenticationEntryPoint,
            JsonAccessDeniedHandler accessDeniedHandler) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Value("${app.cors.allowed-origins:}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // stateless/JWT: sem CSRF, sem sessão server-side
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        // --- públicos (spec auth.md §7) ---
                        .requestMatchers(
                                HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh")
                        .permitAll()
                        // rotas públicas por método e caminho exatos (spec
                        // auth.md §7): RSVP por token opaco (guests.md §4) e
                        // lista pública de presentes (registry.md §4); todo o
                        // resto exige Bearer
                        .requestMatchers(HttpMethod.GET, "/api/v1/rsvp/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/rsvp/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/registry/public/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/registry/public/*/items/*/reserve")
                        .permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/registry/public/*/items/*/reserve")
                        .permitAll()
                        // healthcheck do container Docker (infra/compose): só o
                        // estado agregado. As demais rotas do Actuator não são
                        // servidas a ninguém por esta porta (spec auth.md §7): sem
                        // esta regra, cairiam em "autenticado" e qualquer conta
                        // leria métricas e detalhes de infraestrutura.
                        .requestMatchers("/actuator/health")
                        .permitAll()
                        .requestMatchers("/actuator", "/actuator/**")
                        .denyAll()
                        // documentação OpenAPI (spec api.md §12): anônima quando
                        // habilitada; com SPRINGDOC_ENABLED=false os endpoints
                        // nem existem e a resposta é 404, não 401. A variante
                        // /v3/api-docs.yaml não é do contrato e segue exigindo
                        // Bearer.
                        .requestMatchers(
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/swagger-config")
                        .permitAll()
                        // --- tudo mais exige Bearer ---
                        .anyRequest()
                        .authenticated())
                .exceptionHandling(ex ->
                        ex.authenticationEntryPoint(authenticationEntryPoint).accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Origins do front-end: env {@code CORS_ALLOWED_ORIGINS} (separadas por vírgula).
     * Vazio = nenhum cross-origin liberado (mesma origem continua funcionando).
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Request-Id"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
