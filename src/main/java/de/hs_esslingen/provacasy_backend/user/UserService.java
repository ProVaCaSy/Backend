package de.hs_esslingen.provacasy_backend.user;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;

/**
 * Verwaltet die lokalen Benutzerinformationen der Anwendung.
 * Synchronisiert die Profildaten aus Keycloak mit PostgreSQL
 * und ermöglicht die Suche nach Fakultätsmitgliedern.
 *
 * Die Autorisierung erfolgt weiterhin anhand des aktuellen JWTs.
 */
@Service
public class UserService {

    // Dependency Injection
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public User syncCurrentUser(Jwt jwt) {

        // Keycloak-Subject als stabilen lokalen Primärschlüssel verwenden
        UUID id = UUID.fromString(jwt.getSubject());

        // Erforderliche Profildaten aus den JWT-Claims übernehmen
        String firstName = requiredClaim(jwt, "given_name");
        String lastName = requiredClaim(jwt, "family_name");
        String email = requiredClaim(jwt, "email");

        // Vorhandenen Benutzer laden oder beim ersten Aufruf neu anlegen
        User user = userRepository.findById(id)
                .orElseGet(() -> new User(
                        id, firstName, lastName, email
                ));

        // Lokale Profildaten mit den aktuellen JWT-Daten synchronisieren
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setFacultyMember(isFacultyMember(jwt));

        return userRepository.save(user);
    }

    // Fakultätsmerkmal für Personensuche und Statistik ermitteln
    // Dieses Merkmal wird nicht für die Autorisierung verwendet
    private boolean isFacultyMember(Jwt jwt) {
        Object groups = jwt.getClaim("groups");
        if (!(groups instanceof Collection<?> values)) {
            return false;
        }
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(group -> group.substring(group.lastIndexOf('/') + 1))
                .anyMatch(group -> group.equals("professors") || group.equals("dekanat"));
    }

    // Lokalen Benutzer anhand seiner Keycloak-UUID laden
    @Transactional(readOnly = true)
    public User findById(UUID id) {

        return userRepository.findById(id)
                .orElseThrow(() -> new InvalidRequestException(
                        "User with ID " + id + " was not found."
                ));
    }

    // Personensuche für Sekretariat und Dekanat. Leerzeichen am Rand werden ignoriert,
    // ein leerer Suchtext ist ungültig (400), sonst käme die ganze Fakultät zurück.
    @Transactional(readOnly = true)
    public List<User> searchFacultyMembers(String search) {

        String term = search == null ? "" : search.trim();

        if (term.isEmpty()) {
            throw new InvalidRequestException(
                    "Search term must not be empty."
            );
        }

        return userRepository.searchFacultyMembers(term);
    }

    // Verhindert die Speicherung unvollständiger Benutzerprofile.
    private String requiredClaim(Jwt jwt, String name) {

        String value = jwt.getClaimAsString(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing Keycloak claim: " + name
            );
        }

        return value;
    }
}