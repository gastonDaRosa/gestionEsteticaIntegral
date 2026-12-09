package com.gestionesteticaintegral.shared.security;

import java.io.IOException;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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

// Autentica toda petición que traiga un token Bearer; las reglas de acceso están en SecurityConfig.
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository users;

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
                var authorities = new java.util.ArrayList<SimpleGrantedAuthority>();
                authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
                if (user.getRole() == com.gestionesteticaintegral.domain.Role.COLLABORATOR)
                    user.getPermissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p.name())));
                var authentication = new UsernamePasswordAuthenticationToken(user.getId(), null, authorities);
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
            } catch (UnauthorizedException exception) {
                // Sin autenticación: las rutas públicas siguen y las protegidas responden 401.
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
