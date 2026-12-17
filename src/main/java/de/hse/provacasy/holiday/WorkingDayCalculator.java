package de.hse.provacasy.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import de.hse.provacasy.exception.InvalidRequestException;

@Component
public class WorkingDayCalculator {
    private final PublicHolidayService holidayService;

    public WorkingDayCalculator(PublicHolidayService holidayService) {
        this.holidayService = holidayService;
    }

    public Set<LocalDate> holidaysForYear(int year) {
        return holidayService.getHolidays(year).stream()
                .map(PublicHolidayService.Holiday::date).collect(Collectors.toUnmodifiableSet());
    }

    public boolean isWorkingDay(LocalDate date, Set<LocalDate> holidays) {
        return date.getDayOfWeek() != DayOfWeek.SATURDAY
                && date.getDayOfWeek() != DayOfWeek.SUNDAY && !holidays.contains(date);
    }

    public int countWorkingDays(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new InvalidRequestException("A valid date range is required.");
        }
        PublicHolidayService.resolveYear(from.getYear());
        PublicHolidayService.resolveYear(to.getYear());

        Set<LocalDate> holidays = new HashSet<>();
        for (int year = from.getYear(); year <= to.getYear(); year++) {
            holidays.addAll(holidaysForYear(year));
        }
        
        return Math.toIntExact(from.datesUntil(to.plusDays(1))
                .filter(date -> isWorkingDay(date, holidays)).count());
    }
}
