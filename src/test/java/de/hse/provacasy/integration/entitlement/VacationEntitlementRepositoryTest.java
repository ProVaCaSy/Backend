package de.hse.provacasy.integration.entitlement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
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

import de.hse.provacasy.entitlement.VacationEntitlement;
import de.hse.provacasy.entitlement.VacationEntitlementId;
import de.hse.provacasy.entitlement.VacationEntitlementRepository;
import de.hse.provacasy.user.User;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class VacationEntitlementRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    private VacationEntitlementRepository entitlementRepository;

    @Autowired
    private TestEntityManager entityManager;

    private User prof;

    @BeforeEach
    void setUp() {
        prof = entityManager.persist(new User(UUID.randomUUID(), "Max", "Mustermann", "max@example.com"));
    }

    @Test
    void findsByCompositeKey() {
        save(prof, 2026, 30);
        entityManager.clear();

        Optional<VacationEntitlement> loaded =
                entitlementRepository.findById(new VacationEntitlementId(prof.getId(), (short) 2026));

        assertTrue(loaded.isPresent());
        assertEquals((short) 30, loaded.get().getDays());
        assertEquals((short) 2026, loaded.get().getYear());
    }

    @Test
    void findsLatestBeforeYear() {
        save(prof, 2024, 30);
        save(prof, 2025, 28);

        Optional<VacationEntitlement> latest = entitlementRepository.findLatestBefore(prof.getId(), (short) 2027);

        assertTrue(latest.isPresent());
        assertEquals((short) 2025, latest.get().getYear());
        assertEquals((short) 28, latest.get().getDays());
    }

    @Test
    void latestBeforeSkipsSameYear() {
        save(prof, 2026, 32);

        assertTrue(entitlementRepository.findLatestBefore(prof.getId(), (short) 2026).isEmpty());
    }

    @Test
    void latestBeforeSkipsOtherUser() {
        User colleague = entityManager.persist(
                new User(UUID.randomUUID(), "Erika", "Musterfrau", "erika@example.com"));
        save(colleague, 2025, 35);

        assertTrue(entitlementRepository.findLatestBefore(prof.getId(), (short) 2026).isEmpty());
    }

    @Test
    void findsAllOfYear() {
        User colleague = entityManager.persist(
                new User(UUID.randomUUID(), "Erika", "Musterfrau", "erika@example.com"));
        save(prof, 2026, 30);
        save(colleague, 2026, 25);
        save(prof, 2025, 30);   // anderes Jahr, gehört nicht dazu

        List<VacationEntitlement> result = entitlementRepository.findByIdYear((short) 2026);

        assertEquals(2, result.size());
    }

    @Test
    void rejectsNegativeDays() {
        VacationEntitlement invalid = new VacationEntitlement(prof, (short) 2026, (short) -1);

        assertThrows(DataIntegrityViolationException.class, () -> entitlementRepository.saveAndFlush(invalid));
    }

    private void save(User user, int year, int days) {
        entitlementRepository.save(new VacationEntitlement(user, (short) year, (short) days));
        entityManager.flush();
    }
}
