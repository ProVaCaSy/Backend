package de.hs_esslingen.provacasy_backend.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;

/**
 * Berechnet die tatsächlichen Arbeitstage eines inklusiven Zeitraums.
 * Schließt Wochenenden, gesetzliche Feiertage und
 * projektspezifische arbeitsfreie Tage aus.
 * Unterstützt auch Abwesenheiten über mehrere Kalenderjahre.
 */
@Component
public class WorkingDayCalculator {

    private final PublicHolidayService holidayService;

    public WorkingDayCalculator(PublicHolidayService holidayService) {
        this.holidayService = holidayService;
    }

    // Für die Arbeitstageberechnung werden nur Datumswerte benötigt.
    // Ein Set verhindert doppelte Tage und ermöglicht Mitgliedschaftsprüfungen
    public Set<LocalDate> holidaysForYear(int year) {
        return holidayService.getHolidays(year).stream()
                .map(PublicHolidayService.Holiday::date).collect(Collectors.toUnmodifiableSet());
    }

    // Ein Arbeitstag ist weder Samstag noch Sonntag noch Feiertag
    public boolean isWorkingDay(LocalDate date, Set<LocalDate> holidays) {
        return date.getDayOfWeek() != DayOfWeek.SATURDAY
                && date.getDayOfWeek() != DayOfWeek.SUNDAY && !holidays.contains(date);
    }

    // Berechnet die Arbeitstage zwischen zwei inklusiven Datumsgrenzen
    public int countWorkingDays(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new InvalidRequestException("A valid date range is required.");
        }
        PublicHolidayService.resolveYear(from.getYear());
        PublicHolidayService.resolveYear(to.getYear());

        // Feiertage aller vom Zeitraum betroffenen Jahre berücksichtigen
        Set<LocalDate> holidays = new HashSet<>();
        for (int year = from.getYear(); year <= to.getYear(); year++) {
            holidays.addAll(holidaysForYear(year));
        }
        
        // datesUntil() behandelt das Enddatum exklusiv.
        // Durch plusDays(1) wird auch der letzte Urlaubstag berücksichtigt
        return Math.toIntExact(from.datesUntil(to.plusDays(1))
                .filter(date -> isWorkingDay(date, holidays)).count());
    }
}
