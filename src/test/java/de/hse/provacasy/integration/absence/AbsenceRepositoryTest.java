package de.hse.provacasy.integration.absence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceStatus;
import de.hse.provacasy.user.User;

// PostgreSQL statt H2, weil das Schema btree_gist und den Enum Typ absence_status nutzt.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class AbsenceRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    private AbsenceRepository absenceRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User prof;

    @BeforeEach
    void setUp() {
        prof = entityManager.persist(new User(UUID.randomUUID(), "Max", "Mustermann", "max@example.com"));
    }

    @Test
    void savesAndLoadsAllFields() {
        Absence saved = absenceRepository.save(new Absence(prof, prof, dec(21), dec(23), "Urlaub", AbsenceStatus.OPEN));
        // clear, damit findById aus der Datenbank liest und nicht aus dem Hibernate Cache.
        entityManager.flush();
        entityManager.clear();

        Absence loaded = absenceRepository.findById(saved.getId()).orElseThrow();

        assertEquals(prof.getId(), loaded.getUser().getId());
        assertEquals(prof.getId(), loaded.getCreatedFrom().getId());
        assertEquals(dec(21), loaded.getStartDate());
        assertEquals(dec(23), loaded.getEndDate());
        assertEquals("Urlaub", loaded.getTitle());
        assertEquals(AbsenceStatus.OPEN, loaded.getStatus());
        assertEquals((short) 0, loaded.getVersion());
        assertNotNull(loaded.getCreatedAt());
        assertNull(loaded.getUpdatedFrom());
        assertNull(loaded.getUpdatedAt());
    }

    @Test
    void detectsOverlap() {
        saveAbsence(prof, 21, 23, AbsenceStatus.APPROVED);

        assertTrue(absenceRepository.existsOverlap(prof, dec(22), dec(24)));
    }

    @Test
    void sharedDayIsOverlap() {
        saveAbsence(prof, 21, 23, AbsenceStatus.OPEN);

        assertTrue(absenceRepository.existsOverlap(prof, dec(23), dec(25)));
    }

    @Test
    void nextDayIsNoOverlap() {
        saveAbsence(prof, 21, 23, AbsenceStatus.OPEN);

        assertFalse(absenceRepository.existsOverlap(prof, dec(24), dec(26)));
    }

    @Test
    void rejectedIsNoOverlap() {
        saveAbsence(prof, 21, 23, AbsenceStatus.REJECTED);

        assertFalse(absenceRepository.existsOverlap(prof, dec(21), dec(23)));
    }

    @Test
    void otherUserIsNoOverlap() {
        User colleague = entityManager.persist(
                new User(UUID.randomUUID(), "Erika", "Musterfrau", "erika@example.com"));
        saveAbsence(colleague, 21, 23, AbsenceStatus.APPROVED);

        assertFalse(absenceRepository.existsOverlap(prof, dec(21), dec(23)));
    }

    @Test
    void updateIgnoresItself() {
        Absence existing = saveAbsence(prof, 21, 23, AbsenceStatus.OPEN);

        assertFalse(absenceRepository.existsOverlapExcluding(prof, dec(22), dec(24), existing.getId()));
        assertTrue(absenceRepository.existsOverlapExcluding(prof, dec(22), dec(24), existing.getId() + 1));
    }

    @Test
    void constraintRejectsOverlap() {
        saveAbsence(prof, 21, 23, AbsenceStatus.APPROVED);

        Absence overlapping = new Absence(prof, prof, dec(22), dec(24), null, AbsenceStatus.OPEN);
        assertThrows(DataIntegrityViolationException.class, () -> absenceRepository.saveAndFlush(overlapping));
    }

    @Test
    void findInPeriodSortsByStart() {
        saveAbsence(prof, 28, 30, AbsenceStatus.OPEN);
        saveAbsence(prof, 14, 16, AbsenceStatus.APPROVED);
        saveAbsence(prof, 1, 3, AbsenceStatus.APPROVED);   // liegt vor dem Zeitraum

        List<Absence> result = absenceRepository.findInPeriod(dec(10), dec(31));

        assertEquals(2, result.size());
        assertEquals(dec(14), result.get(0).getStartDate());
        assertEquals(dec(28), result.get(1).getStartDate());
    }

    @Test
    void findInPeriodFiltersByStatus() {
        saveAbsence(prof, 14, 16, AbsenceStatus.APPROVED);
        saveAbsence(prof, 28, 30, AbsenceStatus.OPEN);

        List<Absence> result = absenceRepository.findInPeriodWithStatus(dec(1), dec(31), AbsenceStatus.OPEN);

        assertEquals(1, result.size());
        assertEquals(AbsenceStatus.OPEN, result.get(0).getStatus());
    }

    private Absence saveAbsence(User user, int from, int to, AbsenceStatus status) {
        Absence absence = absenceRepository.save(new Absence(user, user, dec(from), dec(to), null, status));
        entityManager.flush();
        return absence;
    }

    private static LocalDate dec(int day) {
        return LocalDate.of(2026, 12, day);
    }
}
