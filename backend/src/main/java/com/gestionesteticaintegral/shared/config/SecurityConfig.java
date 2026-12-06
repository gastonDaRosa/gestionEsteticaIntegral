package com.gestionesteticaintegral.shared.config;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import tools.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.security.JwtAuthenticationFilter;
import com.gestionesteticaintegral.shared.security.RateLimitFilter;
import com.gestionesteticaintegral.shared.security.RateLimiter;

/**
 * Configuración base de seguridad y CORS (RF01 / RNF01).
 * Roles contemplados: ADMIN, COLABORADOR, CLIENTE.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
            UserRepository users, ObjectMapper mapper, ObjectProvider<RateLimiter> rateLimiter) throws Exception {
        AuthenticationEntryPoint entryPoint = (request, response, exception) -> {
            response.setStatus(401);
            response.setContentType("application/problem+json");
            mapper.writeValue(response.getOutputStream(),
                    ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                            "Debe iniciar sesión con una cuenta habilitada"));
        };
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/problem+json");
                            mapper.writeValue(response.getOutputStream(),
                                    ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                                            "No tiene permisos para realizar esta operación"));
                        }))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, users),
                        UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings/preview").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/agenda").hasAnyRole("ADMIN", "COLLABORATOR")
                        .requestMatchers("/api/v1/admin/professionals", "/api/v1/admin/professionals/**")
                                .hasAnyRole("ADMIN", "COLLABORATOR")
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/services").hasAnyAuthority("ROLE_ADMIN", "MANAGE_SERVICES", "MANAGE_AGENDA")
                        .requestMatchers("/api/v1/admin/services", "/api/v1/admin/services/**").hasAnyAuthority("ROLE_ADMIN", "MANAGE_SERVICES")
                        .requestMatchers("/api/v1/admin/agenda", "/api/v1/admin/agenda/**")
                                .hasAnyAuthority("ROLE_ADMIN", "MANAGE_AGENDA")
                        .requestMatchers("/api/v1/admin/users", "/api/v1/admin/users/**").hasRole("ADMIN")
                        .requestMatchers(
                                "/api/v1/health",
                                "/api/v1/auth/**",
                                "/api/v1/catalog/public/**",
                                "/api/v1/webhooks/**",
                                "/actuator/health",
                                "/actuator/health/**")
                        .permitAll()
                        .anyRequest().authenticated());

        // Issue #136: después de CORS (el 429 lleva los headers que el navegador necesita para leerlo)
        // y antes de autenticar. Sin el bean (rate-limit desactivado o tests de controller) no se agrega.
        rateLimiter.ifAvailable(limiter ->
                http.addFilterAfter(new RateLimitFilter(limiter, mapper), CorsFilter.class));

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(allowedOrigins.split(",")));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Idempotency-Key"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }
}
