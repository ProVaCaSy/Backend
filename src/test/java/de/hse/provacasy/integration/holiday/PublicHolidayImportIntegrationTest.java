package de.hse.provacasy.integration.holiday;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.holiday.HolidayApiClient;
import de.hse.provacasy.holiday.PublicHoliday;
import de.hse.provacasy.holiday.PublicHolidayImportYearRepository;
import de.hse.provacasy.holiday.PublicHolidayRepository;
import de.hse.provacasy.holiday.PublicHolidayYearLoader;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(PublicHolidayYearLoader.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PublicHolidayImportIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired private PublicHolidayYearLoader loader;
    @Autowired private PublicHolidayRepository repository;
    @Autowired private PublicHolidayImportYearRepository importedYears;
    @MockitoBean private HolidayApiClient client;

    @BeforeEach
    void cleanDatabase() {
        importedYears.deleteAllInBatch();
        repository.deleteAllInBatch();
    }

    @Test
    void shouldReplacePartialImportAndReuseCompleteYearFromDatabase() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        repository.saveAndFlush(new PublicHoliday(from, "Old partial data"));
        when(client.fetchHolidays(2026)).thenReturn(List.of(
                new PublicHoliday(from, "Neujahr"), new PublicHoliday(to, "Silvester")));

        loader.load(2026);
        assertTrue(importedYears.existsById((short) 2026));
        assertEquals(2, repository.findByHolidayDateBetweenOrderByHolidayDate(from, to).size());
        assertEquals("Neujahr", loader.load(2026).getFirst().getName());
        verify(client, times(1)).fetchHolidays(2026);
    }
}
