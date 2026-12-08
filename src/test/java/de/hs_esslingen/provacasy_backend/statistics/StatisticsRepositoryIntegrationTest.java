package de.hs_esslingen.provacasy_backend.statistics;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.hs_esslingen.provacasy_backend.absence.Absence;
import de.hs_esslingen.provacasy_backend.absence.AbsenceRepository;
import de.hs_esslingen.provacasy_backend.absence.AbsenceStatus;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserRepository;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class StatisticsRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired UserRepository users;
    @Autowired AbsenceRepository absences;

    @Test
    void filtersFacultyMembersAndFindsOnlyOverlappingAbsencesOfRequestedUser() {
        User professor = user("Professor", true);
        User other = user("Other", true);
        User student = user("Student", false);
        assertEquals(2, users.findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc().size());
        assertTrue(users.findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc().stream()
                .noneMatch(u -> u.getId().equals(student.getId())));

        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        Absence relevant = absences.saveAndFlush(new Absence(professor, professor,
                from.minusDays(2), from.plusDays(2), "Vacation", AbsenceStatus.OPEN));
        absences.saveAndFlush(new Absence(professor, professor,
                to.plusDays(1), to.plusDays(3), "Later", AbsenceStatus.APPROVED));
        absences.saveAndFlush(new Absence(other, other,
                from, from.plusDays(2), "Other", AbsenceStatus.OPEN));

        var result = absences.findInPeriodForUser(professor.getId(), from, to);
        assertEquals(1, result.size());
        assertEquals(relevant.getId(), result.getFirst().getId());
    }

    private User user(String name, boolean facultyMember) {
        User user = new User(UUID.randomUUID(), name, "Test", UUID.randomUUID() + "@example.com");
        user.setFacultyMember(facultyMember);
        return users.saveAndFlush(user);
    }
}
