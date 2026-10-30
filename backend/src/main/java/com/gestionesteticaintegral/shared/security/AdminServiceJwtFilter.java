package com.gestionesteticaintegral.shared.security;

import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.filter.OncePerRequestFilter;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

// Conecta el JWT propio con Spring Security únicamente en la API de esta issue.
@RequiredArgsConstructor
public class AdminServiceJwtFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository users;
    private final AuthenticationEntryPoint entryPoint;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.equals("/api/v1/admin/services") || path.startsWith("/api/v1/admin/services/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null) {
            try {
                if (!header.regionMatches(true, 0, "Bearer ", 0, 7)) {
                    throw new UnauthorizedException("La sesión no es válida");
                }
                var claims = jwtService.validateToken(header.substring(7));
                var user = users.findById(claims.userId())
                        .filter(account -> account.getStatus() == UserStatus.ACTIVE)
                        .orElseThrow(() -> new UnauthorizedException("La cuenta no está habilitada"));
                // Usa el rol vigente para respetar bloqueos y cambios posteriores al login.
                var authentication = new UsernamePasswordAuthenticationToken(user.getId(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
            } catch (UnauthorizedException exception) {
                SecurityContextHolder.clearContext();
                entryPoint.commence(request, response, new BadCredentialsException(exception.getMessage()));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
