package cl.duoc.vidasalud.bff.config;

import cl.duoc.vidasalud.bff.filter.RequestLoggingFilter;
import cl.duoc.vidasalud.bff.security.CustomAccessDeniedHandler;
import cl.duoc.vidasalud.bff.security.CustomAuthenticationEntryPoint;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // 1. Desactivar CSRF y configurar gestión de sesiones STATELESS
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {
                })
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 2. Manejo de excepciones de seguridad 401 y 403 con JSON personalizado
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler))

                // 3. Reglas de autorización por endpoint solicitadas en la pauta EP1
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Atenciones Médicas: Admin, Recepcionista, Paciente
                        .requestMatchers("/api/appointments/**")
                        .hasAnyRole("Admin", "Recepcionista", "Paciente")

                        // Catálogo: Admin, Recepcionista
                        .requestMatchers("/api/catalog/**")
                        .hasAnyRole("Admin", "Recepcionista")

                        // Reportería: Admin
                        .requestMatchers("/api/report/**")
                        .hasRole("Admin")

                        // Auditoría: Admin, Auditor
                        .requestMatchers("/api/audit/**")
                        .hasAnyRole("Admin", "Auditor")

                        // Administración RabbitMQ: Admin exclusivo
                        .requestMatchers("/api/admin/amqp/**")
                        .hasRole("Admin")

                        // Administración Kafka (EP5 / EP6): Admin exclusivo
                        .requestMatchers("/api/admin/kafka/**")
                        .hasRole("Admin")

                        // Notificaciones: Admin, Recepcionista, Paciente, Auditor
                        .requestMatchers("/api/notifications/**")
                        .hasAnyRole("Admin", "Recepcionista", "Paciente", "Auditor")

                        .requestMatchers("/api/me").authenticated()
                        .anyRequest().authenticated())

                // 4. Configurar OAuth2 Resource Server con JWT
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler))
                .addFilterAfter(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                            throws ServletException, IOException {
                        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                        if (auth != null && auth.isAuthenticated()) {
                            req.setAttribute(RequestLoggingFilter.VERIFIED_USER_ATTR, auth.getName());
                        }
                        chain.doFilter(req, res);
                    }
                }, BearerTokenAuthenticationFilter.class);

        return http.build();
    }
}
