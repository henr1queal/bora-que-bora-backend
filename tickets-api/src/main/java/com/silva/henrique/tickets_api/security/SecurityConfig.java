package com.silva.henrique.tickets_api.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter,
                                            PurchaseRateLimitFilter purchaseRateLimitFilter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // /error é um forward interno do container (não um request novo) — o JwtAuthenticationFilter
                        // não roda de novo nele (OncePerRequestFilter ignora dispatch de erro por padrão), então sem
                        // isso qualquer exceção (400/404/409...) virava 403 aqui, mascarando o status real.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                // Sem isso, "não autenticado" aqui vira 403 por padrão, não 401 — o frontend só tenta
                // renovar o token automaticamente em 401, então o access token expirar virava 403 sem
                // retry, exigindo F5 manual pra funcionar de novo.
                //
                // Escrevemos o corpo direto (em vez de response.sendError, que cai no /error padrão do
                // Spring com "error":"Unauthorized" cru, em inglês) pro frontend mostrar uma mensagem
                // decente em vez de "VIP: Unauthorized" — mesmo formato { "error": "..." } que o
                // GlobalExceptionHandler do core-api já usa.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        (request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"error\":\"Sessão expirada. Faça login novamente.\"}");
                        }))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(purchaseRateLimitFilter, JwtAuthenticationFilter.class);
        return http.build();
    }
}
