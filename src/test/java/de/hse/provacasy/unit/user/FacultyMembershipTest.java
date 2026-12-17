package de.hse.provacasy.unit.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserRepository;
import de.hse.provacasy.user.UserService;

class FacultyMembershipTest {
    @Test
    void updatesMembershipWhenTheUserIsSynchronized() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository);
        User user = new User(UUID.randomUUID(), "Max", "Muster", "max@example.com");
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertTrue(service.syncCurrentUser(jwt(user, "/professors")).isFacultyMember());
        assertTrue(service.syncCurrentUser(jwt(user, "dekanat")).isFacultyMember());
        assertFalse(service.syncCurrentUser(jwt(user, "/staff")).isFacultyMember());
        assertFalse(service.syncCurrentUser(jwt(user, "/students")).isFacultyMember());
    }

    private Jwt jwt(User user, String group) {
        return Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(user.getId().toString()).claim("given_name", user.getFirstName())
                .claim("family_name", user.getLastName()).claim("email", user.getEmail())
                .claim("groups", List.of(group)).build();
    }
}
