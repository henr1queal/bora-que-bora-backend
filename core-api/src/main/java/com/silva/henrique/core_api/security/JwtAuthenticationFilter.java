package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.company.CompanyRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CompanyRepository companyRepository;

    public JwtAuthenticationFilter(JwtService jwtService, CompanyRepository companyRepository) {
        this.jwtService = jwtService;
        this.companyRepository = companyRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            try {
                AuthenticatedPrincipal principal = jwtService.parsePrincipal(header.substring("Bearer ".length()));
                principal = resolveCompanyIfMissing(principal);
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (RuntimeException ignored) {
                // token ausente/inválido/expirado — segue sem autenticar, quem barra é authorizeHttpRequests
            }
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Claim companyId fica desatualizada se a empresa foi criada depois do token ser emitido.
     * Company nunca é excluída, então essa consulta é segura de cachear implicitamente por request.
     */
    private AuthenticatedPrincipal resolveCompanyIfMissing(AuthenticatedPrincipal principal) {
        if (principal.companyId() != null) {
            return principal;
        }
        return companyRepository.findByOwnerUserId(principal.userId())
                .map(company -> new AuthenticatedPrincipal(principal.userId(), company.getId()))
                .orElse(principal);
    }
}
