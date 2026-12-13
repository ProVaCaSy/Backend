
package de.hs_esslingen.provacasy_backend.user;

import java.util.List;

import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.hs_esslingen.provacasy_backend.api.UsersApi;
import de.hs_esslingen.provacasy_backend.dto.Role;
import de.hs_esslingen.provacasy_backend.dto.User;

/**
 * REST-Schnittstelle für Benutzerinformationen und Personensuche.
 * Liefert das Profil des angemeldeten Benutzers einschließlich
 * seiner aktuellen Fachrolle an das Frontend.
 */
@RestController
@RequestMapping("/api")
public class UserController implements UsersApi {

    private final UserService userService;
    private final UserMapper userMapper;

    public UserController(UserService userService, UserMapper userMapper) {
        this.userService = userService;
        this.userMapper = userMapper;
    }

    @Override
    public ResponseEntity<User> getCurrentUser() {

        // Bereits geprüfte Authentifizierung aus Spring Security abrufen.
        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

         // Sicherstellen, dass eine JWT-Authentifizierung vorliegt
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "No authenticated user"
            );
        }

        // Benutzer in PostgreSQL anlegen / aktualisieren
        de.hs_esslingen.provacasy_backend.user.User savedUser =
                userService.syncCurrentUser(jwtAuth.getToken());

        // Spring-Security-Authority in den OpenAPI-Rollentyp umwandeln
        Role role = resolveRole(authentication);

        // Datenbank-Entity in OpenAPI-DTO umwandeln
        User dto = new User();

        dto.setId(savedUser.getId());
        dto.setFirstName(savedUser.getFirstName());
        dto.setLastName(savedUser.getLastName());
        dto.setEmail(savedUser.getEmail());
        dto.setRole(role);

        return ResponseEntity.ok(dto);
    }

    // Personensuche für die Personenauswahl, wenn Sekretariat oder Dekanat für andere eintragen.
    // Als Rolle steht PROFESSOR im Ergebnis: Jede Person der Fakultät ist mindestens Professor.
    // Eine höhere Rolle steht nur im Token der jeweiligen Person, nicht in der Datenbank.
    @Override
    @PreAuthorize("hasAnyRole('SECRETARIAT', 'DEAN')")
    public ResponseEntity<List<User>> searchUsers(String search) {

        List<User> result = userService.searchFacultyMembers(search)
                .stream()
                .map(user -> userMapper.toDto(user, Role.PROFESSOR))
                .toList();

        return ResponseEntity.ok(result);
    }

    private Role resolveRole(Authentication authentication) {

        if (hasRole(authentication, "ROLE_DEAN")) {
            return Role.DEAN;
        }

        if (hasRole(authentication, "ROLE_SECRETARIAT")) {
            return Role.SECRETARIAT;
        }

        if (hasRole(authentication, "ROLE_PROFESSOR")) {
            return Role.PROFESSOR;
        }

        return null;
    }

    private boolean hasRole(
            Authentication authentication,
            String role
    ) {
        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals(role));
    }
}
