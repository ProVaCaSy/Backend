package de.hse.provacasy.user;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hse.provacasy.exception.InvalidRequestException;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public User syncCurrentUser(Jwt jwt) {
        UUID id = UUID.fromString(jwt.getSubject());

        String firstName = requiredClaim(jwt, "given_name");
        String lastName = requiredClaim(jwt, "family_name");
        String email = requiredClaim(jwt, "email");

        User user = userRepository.findById(id)
                .orElseGet(() -> new User(
                        id, firstName, lastName, email
                ));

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
