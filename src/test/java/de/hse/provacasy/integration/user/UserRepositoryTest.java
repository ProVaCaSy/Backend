package de.hse.provacasy.integration.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserRepository;

// Prüft die Suchabfrage searchFacultyMembers gegen ein echtes PostgreSQL (Aufbau wie AbsenceRepositoryTest).
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class UserRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        save("Klaus", "Jost", true);
        save("Anna", "Becker", true);
        save("Jonas", "Weber", true);
        // Kein Mitglied der Fakultät (zum Beispiel Studierende): darf nie gefunden werden
        save("Josef", "Student", false);
    }

    @Test
    void searchShouldIgnoreUpperAndLowerCase() {
        List<User> result = userRepository.searchFacultyMembers("JOST");

        assertEquals(1, result.size());
        assertEquals("Klaus", result.get(0).getFirstName());
    }

    @Test
    void searchShouldFindPartOfFirstOrLastName() {
        // "jo" steckt in "Jost" (Nachname) und in "Jonas" (Vorname), sortiert nach Nachname
        List<User> result = userRepository.searchFacultyMembers("jo");

        assertEquals(List.of("Jost", "Weber"), result.stream().map(User::getLastName).toList());
    }

    @Test
    void searchShouldFindFullName() {
        List<User> result = userRepository.searchFacultyMembers("anna beck");

        assertEquals(1, result.size());
        assertEquals("Becker", result.get(0).getLastName());
    }

    @Test
    void searchShouldNotFindUsersOutsideTheFaculty() {
        assertTrue(userRepository.searchFacultyMembers("Student").isEmpty());
    }

    private void save(String firstName, String lastName, boolean facultyMember) {
        User user = new User(UUID.randomUUID(), firstName, lastName,
                firstName.toLowerCase() + "@example.com");
        user.setFacultyMember(facultyMember);
        userRepository.saveAndFlush(user);
    }
}
