
package de.hs_esslingen.provacasy_backend.security;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Übersetzt die Gruppen eines validierten Keycloak-JWTs
 * in die Fachrollen von ProVaCaSy.
 * Bei mehreren Gruppen wird die höchste Fachrolle vergeben.
 */
@Component
public class KeycloakJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {

        // Gruppen aus dem JWT auslesen und Fachrolle bestimmen.
        Set<String> groups = extractGroups(jwt);
        String role = resolveRole(groups);

        // Spring Security erwartet bei hasRole() das Präfix ROLE_.
        // Ohne Fachrolle wird eine leere Berechtigungsliste verwendet.
        List<SimpleGrantedAuthority> authorities =
                role == null
                    ? List.of()
                    : List.of(
                        new SimpleGrantedAuthority("ROLE_" + role)
                    );

        // Authentifizierungsobjekt mit Token, Berechtigungen
        // und eindeutiger Benutzeridentität erzeugen.
        return new JwtAuthenticationToken(
                jwt,
                authorities,
                jwt.getSubject()
        );
    }

    private Set<String> extractGroups(Jwt jwt) {

        Object claim = jwt.getClaim("groups");

        // Fehlende oder falsch formatierte Gruppeninformationen
        // führen zu einer leeren Gruppenmenge.
        if (!(claim instanceof Collection<?> values)) {
            return Set.of();
        }

        // Nur Strings übernehmen, mögliche Gruppenpfade entfernen
        // und doppelte Gruppennamen vermeiden.
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(group -> group.substring(
                        group.lastIndexOf('/') + 1
                ))
                .collect(Collectors.toSet());
    }

    // Rollenpriorität: Dekanat > Sekretariat > Professor.
    // Nicht unterstützte Gruppen erhalten keine Fachrolle.
    private String resolveRole(Set<String> groups) {

        if (groups.contains("dekanat")) {
            return "DEAN";
        }

        if (groups.contains("staff")) {
            return "SECRETARIAT";
        }

        if (groups.contains("professors")) {
            return "PROFESSOR";
        }

        return null;
    }
}
