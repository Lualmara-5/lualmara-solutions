package com.lualmara.solutions.identidad;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class Seguridad {

    @Bean
    SecurityFilterChain api(HttpSecurity http, Cuentas cuentas) throws Exception {
        return http
                .csrf(csrf -> csrf.spa())
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errores -> errores.authenticationEntryPoint(
                        (req, res, ex) -> res.setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .authorizeHttpRequests(acceso -> acceso
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health", "/api/sesion/csrf", "/openapi.yaml").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categorias").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/coordinacion/carga", "/api/coordinacion/tiempos")
                        .hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.POST, "/api/sesion/entrar").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes").hasRole("TRABAJADOR")
                        .requestMatchers(HttpMethod.GET, "/api/solicitudes/*/responsables").hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.GET, "/api/solicitudes/bandeja-coordinacion").hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/asignacion").hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/cancelacion").hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/pedir-reasignacion").hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/reduccion-capacidad").hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/reduccion-capacidad/decision").hasRole("COORDINADOR")
                        .requestMatchers("/api/sesion/perfil/disponibilidad").hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/*/decision").hasRole("TRABAJADOR")
                        .requestMatchers(HttpMethod.PATCH, "/api/solicitudes/*/prioridad").hasRole("COORDINADOR")
                        .requestMatchers(HttpMethod.PATCH, "/api/solicitudes/*/estado").hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.PATCH, "/api/solicitudes/*").hasRole("TRABAJADOR")
                        .requestMatchers("/api/usuarios", "/api/usuarios/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/sesion/perfil", "/api/solicitudes", "/api/solicitudes/**",
                                "/api/notificaciones", "/api/notificaciones/**").authenticated()
                        .anyRequest().denyAll())
                .formLogin(login -> login
                        .loginPage("/entrar")
                        .loginProcessingUrl("/api/sesion/entrar")
                        .successHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler((req, res, ex) -> res.setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
                .logout(logout -> logout
                        .logoutUrl("/api/sesion/salir")
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_NO_CONTENT)))
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(
                            HttpServletRequest req, HttpServletResponse res, FilterChain cadena
                    ) throws ServletException, IOException {
                        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
                        if (autenticacion != null && autenticacion.getPrincipal() instanceof UsuarioAutenticado usuario
                                && !cuentas.sesionVigente(usuario)) {
                            new SecurityContextLogoutHandler().logout(req, res, autenticacion);
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            return;
                        }
                        cadena.doFilter(req, res);
                    }
                }, AuthorizationFilter.class)
                .build();
    }
}
