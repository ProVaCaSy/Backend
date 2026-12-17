package de.hse.provacasy.unit.holiday;

import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.holiday.HolidayApiClient;
import de.hse.provacasy.holiday.PublicHoliday;
import de.hse.provacasy.holiday.PublicHolidayImportYear;
import de.hse.provacasy.holiday.PublicHolidayImportYearRepository;
import de.hse.provacasy.holiday.PublicHolidayRepository;
import de.hse.provacasy.holiday.PublicHolidayYearLoader;

class PublicHolidayYearLoaderTest {

    private final PublicHolidayRepository repository = mock(PublicHolidayRepository.class);
    private final PublicHolidayImportYearRepository importedYears = mock(PublicHolidayImportYearRepository.class);
    private final HolidayApiClient client = mock(HolidayApiClient.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final PublicHolidayYearLoader loader = new PublicHolidayYearLoader(repository, importedYears, client, entityManager);
    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 12, 31);
    private final List<PublicHoliday> holidays = List.of(new PublicHoliday(from, "Neujahr"), new PublicHoliday(to, "Silvester"));

    @Test
    void shouldUsePersistedYearWithoutCallingApi() {
        when(repository.findByHolidayDateBetweenOrderByHolidayDate(from, to)).thenReturn(holidays);
        when(importedYears.existsById((short) 2026)).thenReturn(true);
        assertEquals(holidays, loader.load(2026));
        verifyNoInteractions(client);
    }

    @Test
    void shouldReplaceIncompleteYearAndMarkImportComplete() {
        List<PublicHoliday> partial = List.of(holidays.getFirst());
        when(repository.findByHolidayDateBetweenOrderByHolidayDate(from, to)).thenReturn(partial);
        when(client.fetchHolidays(2026)).thenReturn(holidays);
        assertEquals(holidays, loader.load(2026));
        var ordered = inOrder(repository, entityManager, importedYears, client);
        ordered.verify(client).fetchHolidays(2026);
        ordered.verify(repository).deleteAllInBatch(partial);
        ordered.verify(entityManager).clear();
        ordered.verify(repository).saveAllAndFlush(holidays);
        ordered.verify(importedYears).saveAndFlush(any(PublicHolidayImportYear.class));
    }

    @Test
    void shouldNotDeleteOrMarkYearIfApiFails() {
        when(repository.findByHolidayDateBetweenOrderByHolidayDate(from, to)).thenReturn(holidays);
        when(client.fetchHolidays(2026)).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));
        assertThrows(ResponseStatusException.class, () -> loader.load(2026));
        verify(repository, never()).deleteAllInBatch(anyList());
        verify(repository, never()).saveAllAndFlush(anyList());
        verify(importedYears, never()).saveAndFlush(any());
    }
}
