package de.hs_esslingen.provacasy_backend.holiday;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit-Tests für die Arbeitstageberechnung.
 * Überprüft Feiertage, Wochenenden, Sondertage,
 * Jahreswechsel und inklusive Datumsgrenzen.
 */

class WorkingDayCalculatorTest {

    private final PublicHolidayService service = mock(PublicHolidayService.class);
    private final WorkingDayCalculator calculator = new WorkingDayCalculator(service);

    @Test
    void shouldExcludeChristmasWeekendAndSpecialDaysAcrossYears() {

        // Feiertage des ersten Jahres simulieren
        when(service.getHolidays(2026)).thenReturn(List.of(
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 24), "Heiligabend"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 25), "Weihnachten"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 26), "Weihnachten"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 31), "Silvester")));
        
        // Feiertage des Folgejahres simulieren
        when(service.getHolidays(2027)).thenReturn(List.of(
                new PublicHolidayService.Holiday(LocalDate.of(2027, 1, 1), "Neujahr")));

        // Erwartete fünf Arbeitstage im gesamten Zeitraum überprüfen
        assertEquals(5, calculator.countWorkingDays(LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 4)));
        
        // Sicherstellen, dass die Feiertage beider Jahre geladen wurden
        verify(service).getHolidays(2026);
        verify(service).getHolidays(2027);
    }

    @Test
    void shouldCountSingleWorkingDayInclusively() {
        LocalDate day = LocalDate.of(2026, 12, 7);
        when(service.getHolidays(2026)).thenReturn(List.of());
        assertEquals(1, calculator.countWorkingDays(day, day));
    }

    @Test
    void shouldRejectReverseRange() {
        LocalDate start = LocalDate.of(2026, 12, 8);
        LocalDate end = LocalDate.of(2026, 12, 7);
        assertThrows(InvalidRequestException.class, () -> calculator.countWorkingDays(start, end));
        verifyNoInteractions(service);
    }
}
