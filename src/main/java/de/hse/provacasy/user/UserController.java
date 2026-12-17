package de.hse.provacasy.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.hse.provacasy.api.UsersApi;
import de.hse.provacasy.dto.RoleDTO;
import de.hse.provacasy.dto.UserDTO;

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
    public ResponseEntity<UserDTO> getCurrentUser() {
        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "No authenticated user"
            );
        }

        User savedUser =
                userService.syncCurrentUser(jwtAuth.getToken());

        RoleDTO role = resolveRole(authentication);

        UserDTO dto = new UserDTO();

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
    public ResponseEntity<List<UserDTO>> searchUsers(String search) {
        List<UserDTO> result = userService.searchFacultyMembers(search)
                .stream()
                .map(user -> userMapper.toDto(user, RoleDTO.PROFESSOR))
                .toList();

        return ResponseEntity.ok(result);
    }

    private RoleDTO resolveRole(Authentication authentication) {
        if (hasRole(authentication, "ROLE_DEAN")) {
            return RoleDTO.DEAN;
        }

        if (hasRole(authentication, "ROLE_SECRETARIAT")) {
            return RoleDTO.SECRETARIAT;
        }

        if (hasRole(authentication, "ROLE_PROFESSOR")) {
            return RoleDTO.PROFESSOR;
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
