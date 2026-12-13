package de.hs_esslingen.provacasy_backend.holiday;

import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;

/**
 * Stellt Feiertage eines Jahres für Kalender und Statistik bereit.
 * Speichert geladene Feiertagsjahre im lokalen Cache,
 * um wiederholte Datenbank- und API-Aufrufe zu vermeiden.
 */
@Service
public class PublicHolidayService {

    private final PublicHolidayYearLoader loader;

    public PublicHolidayService(PublicHolidayYearLoader loader) {
        this.loader = loader;
    }

    // Unveränderliche Feiertagswerte für den RAM-Cache.
    // Dadurch werden keine veränderlichen JPA-Entities gecacht.
    public record Holiday(LocalDate date, String name) {}

    // Ohne Jahresangabe das aktuelle Jahr verwenden.
    // Ungültige Jahresparameter vor der Verarbeitung ablehnen
    public static int resolveYear(Integer year) {
        int resolved = year == null ? Year.now(ZoneId.of("Europe/Berlin")).getValue() : year;
        if (resolved < 2000 || resolved > 9999) {
            throw new InvalidRequestException("Year must be between 2000 and 9999.");
        }
        return resolved;
    }

    // Jedes Feiertagsjahr separat im RAM cachen.
    // Gleichzeitige Cache Misses desselben Jahres synchronisieren
    @Cacheable(cacheNames = "publicHolidays", sync = true)
    public List<Holiday> getHolidays(int year) {

        resolveYear(year);
        
        // Persistente Feiertagsdaten laden und in Cache-Werte umwandeln
        return loader.load(year).stream()
                .map(holiday -> new Holiday(holiday.getHolidayDate(), holiday.getName())).toList();
    }
}
