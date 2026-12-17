package de.hse.provacasy.holiday;

import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import de.hse.provacasy.exception.InvalidRequestException;

@Service
public class PublicHolidayService {
    private final PublicHolidayYearLoader loader;

    public PublicHolidayService(PublicHolidayYearLoader loader) {
        this.loader = loader;
    }

    // Unveränderliche Feiertagswerte für den RAM-Cache.
    // Dadurch werden keine veränderlichen JPA-Entities gecacht.
    public record Holiday(LocalDate date, String name) {}

    public static int resolveYear(Integer year) {
        int resolved = year == null ? Year.now(ZoneId.of("Europe/Berlin")).getValue() : year;
        if (resolved < 2000 || resolved > 9999) {
            throw new InvalidRequestException("Year must be between 2000 and 9999.");
        }
        return resolved;
    }

    @Cacheable(cacheNames = "publicHolidays", sync = true)
    public List<Holiday> getHolidays(int year) {
        resolveYear(year);
        
        return loader.load(year).stream()
                .map(holiday -> new Holiday(holiday.getHolidayDate(), holiday.getName())).toList();
    }
}
