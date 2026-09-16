package com.silva.henrique.core_api.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter,
                                            LoginRateLimitFilter loginRateLimitFilter,
                                            ForgotPasswordRateLimitFilter forgotPasswordRateLimitFilter,
                                            CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // /error é um forward interno do container (não um request novo) — o JwtAuthenticationFilter
                        // não roda de novo nele (OncePerRequestFilter ignora dispatch de erro por padrão), então sem
                        // isso qualquer exceção (400/404/409...) virava 403 aqui, mascarando o status real.
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login", "/auth/refresh", "/auth/logout",
                                "/auth/forgot-password", "/auth/reset-password").permitAll()
                        // "/events/*" (um segmento só) cobre GET /events e GET /events/{id}; "/events/*/ticket-types"
                        // também é público de propósito (página pública do evento mostra os tipos de ingresso e
                        // preço) — os dois usam CurrentUser.companyIdOrNull() e nunca lançam pra anônimo. Não usar
                        // "/events/**" aqui: isso liberaria sem querer sub-recursos administrativos como
                        // /events/{id}/staff, /orders e /door-control, que precisam de autenticação (a checagem
                        // de dono/equipe roda depois, na service layer).
                        .requestMatchers(HttpMethod.GET, "/events", "/events/*", "/events/*/ticket-types",
                                "/companies/*", "/ticket-types/*/batches").permitAll()
                        // Mesmo modelo de confiança do link de redefinição de senha (/auth/reset-password,
                        // acima): posse do token (UUID imprevisível, só chega por e-mail) autoriza a
                        // leitura — a página de aceite de transferência precisa decidir "Entrar"/"Criar
                        // conta" antes de exigir sessão nenhuma.
                        .requestMatchers(HttpMethod.GET, "/ticket-transfers/*").permitAll()
                        .anyRequest().authenticated())
                // Sem isso, o default do Spring Security pra "não autenticado" aqui é 403, não 401 —
                // o front só tenta renovar o token automaticamente em 401 (browser-http.ts), então o
                // access token expirar (15min) virava 403 sem retry, exigindo F5 manual pra funcionar.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        (request, response, authException) -> response.sendError(HttpStatus.UNAUTHORIZED.value())))
                .addFilterBefore(loginRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(forgotPasswordRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * allowCredentials exige origem explícita — não dá pra usar "*" quando o navegador manda cookie.
     * FRONTEND_ORIGIN aceita uma lista separada por vírgula (ex: com e sem "www", ou um domínio
     * de staging junto) — o navegador manda um Origin exato (sem barra final), então cada variante
     * de verdade que o site responde precisa estar na lista.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.frontend-origin}") String frontendOrigin) {
        List<String> allowedOrigins = Arrays.stream(frontendOrigin.split(","))
                .map(String::strip)
                .filter(origin -> !origin.isEmpty())
                .toList();

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
