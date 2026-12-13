package de.hs_esslingen.provacasy_backend.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Zentrale Sicherheitskonfiguration des Backends.
 * Konfiguriert die JWT-basierte Authentifizierung,
 * rollenbasierte Zugriffskontrolle, CORS und die
 * Behandlung von Berechtigungsfehlern.
 */
@Configuration
@EnableMethodSecurity(proxyTargetClass = true)
public class SecurityConfig {

    // Erlaubte Frontend-Origins aus der Anwendungskonfiguration laden,
    // damit lokale Entwicklung und Serverbetrieb unterstützt werden
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    // Definiert die Sicherheitsregeln für eingehende HTTP-Anfragen.
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            KeycloakJwtAuthenticationConverter roleConverter,
            @Qualifier("handlerExceptionResolver")
            HandlerExceptionResolver exceptionResolver
    ) throws Exception {

        http
            // Konfigurierte CORS-Regeln aktivieren.
            .cors(cors -> cors.configurationSource(
                    corsConfigurationSource()))

             // Bearer-Token-basierte API ohne Session-Cookie-Authentifizierung.
            .csrf(csrf -> csrf.disable())

            // Keine serverseitige HTTP-Sitzung zur Authentifizierung verwenden.
            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> auth

                // Healthchecks ohne Anmeldung ermöglichen.
                .requestMatchers(
                    HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/health/**"
                ).permitAll()

                // Profilabruf auch für angemeldete Benutzer ohne Fachrolle erlauben.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/users/me"
                ).authenticated()

                // Alle übrigen Anfragen auf unsere Fachrollen beschränken.
                .anyRequest().hasAnyRole(
                    "PROFESSOR",
                    "SECRETARIAT",
                    "DEAN"
                )
            )

            // Berechtigungsfehler an die zentrale Fehlerbehandlung weiterleiten.
            .exceptionHandling(exceptions -> exceptions
                .accessDeniedHandler((request, response, exception) -> {
                    if (exceptionResolver.resolveException(
                            request, response, null, exception) == null) {
                        response.sendError(403);
                    }
                })
            )

            // JWT-Authentifizierung aktivieren und validierte Tokens
            // über den eigenen Converter in Fachrollen übersetzen.
            .oauth2ResourceServer(oauth ->
                oauth.jwt(jwt ->
                    jwt.jwtAuthenticationConverter(roleConverter)
                )
            );

        return http.build();
    }

    // Definiert die erlaubten Origins, HTTP-Methoden und Header der REST-API.
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration config = new CorsConfiguration();

        config.setAllowedOrigins(allowedOrigins);

        config.setAllowedMethods(
            List.of("GET", "POST", "PUT", "DELETE")
        );
   
        // Authorization für JWTs, Content-Type für JSON-Anfragen.
        config.setAllowedHeaders(
            List.of("Authorization", "Content-Type")
        );

        UrlBasedCorsConfigurationSource source =
            new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/api/**", config);

        return source;
    }
}
