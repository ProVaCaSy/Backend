package de.hs_esslingen.provacasy_backend.holiday;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Client für die externe Feiertags-API von Baden-Württemberg.
 * Ruft Feiertage eines Jahres ab, validiert die Antwort,
 * filtert nicht relevante Einträge und ergänzt projektspezifische
 * arbeitsfreie Tage.
 */
@Component
public class HolidayApiClient {

    private final RestClient restClient;
    private final String apiUrl;

    public HolidayApiClient(@Qualifier("holidayRestClient") RestClient restClient,
            @Value("${app.holidays.api-url:https://feiertage-api.de/api/}") String apiUrl) {
        this.restClient = restClient;
        this.apiUrl = apiUrl;
    }

    public List<PublicHoliday> fetchHolidays(int year) {

        Map<String, Map<String, String>> response = requestHolidays(year);

        // Feiertage chronologisch sortieren und mehrere Feiertage
        // am selben Datum zu einem Eintrag zusammenführen
        Map<LocalDate, String> dates = new TreeMap<>();
        int legalEntries = 0;
        for (var entry : response.entrySet()) {
            String name = entry.getKey();
            if (!isIgnored(name, year)) {
                LocalDate date = parseDate(name, entry.getValue(), year);
                if (!isAddedByApplication(date, year)) {
                    legalEntries++;
                    dates.merge(date, name, (first, second) -> first + " / " + second);
                }
            }
        }

        // Plausibilitätsprüfung anhand erwarteter Feiertagseinträge
        // und feststehender Feiertagsdaten.
        // Der Reformationstag war 2017 eine besondere Ausnahme
        int expectedEntries = year == 2017 ? 13 : 12;
        if (legalEntries != expectedEntries || !hasFixedHolidays(dates, year)) {
            throw unavailable(null);
        }

        // Heiligabend und Silvester gelten entsprechend unseren fachlichen Anforderungen als arbeitsfrei
        dates.put(LocalDate.of(year, 12, 24), "Heiligabend");
        dates.put(LocalDate.of(year, 12, 31), "Silvester");

        // Validierte Daten in persistierbare Entities umwandeln
        return dates.entrySet().stream()
                .map(entry -> new PublicHoliday(entry.getKey(), entry.getValue())).toList();
    }

    private Map<String, Map<String, String>> requestHolidays(int year) {

        // Erstellt die externe Anfrage für das gewünschte Kalenderjahr
        // und beschränkt die Ergebnisse auf Baden-Württemberg
        URI uri = UriComponentsBuilder.fromUriString(apiUrl)
                .queryParam("jahr", year)
                .queryParam("nur_land", "BW")
                .build().toUri();
        
        // Externe JSON-Antwort in eine verschachtelte Java-Map umwandeln.
        Map<String, Map<String, String>> response;
        try {
            response = restClient.get().uri(uri).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
        if (response == null || response.isEmpty()) {
            throw unavailable(null);
        }
        return response;
    }

    // The provider also lists some religious/school holidays in BW.
    // Reformation Day was exceptionally a nationwide holiday in 2017.
    private boolean isIgnored(String name, int year) {
        String normalized = name.toLowerCase(Locale.ROOT);
        return normalized.contains("gründonnerstag")
                || normalized.contains("buß") || normalized.contains("buss")
                || normalized.contains("ostersonntag") || normalized.contains("pfingstsonntag")
                || (normalized.contains("reformation") && year != 2017);
    }

    private LocalDate parseDate(String name, Map<String, String> details, int year) {
        String rawDate = details == null ? null : details.get("datum");
        if (rawDate == null || name.isBlank() || name.length() > 255) {
            throw unavailable(null);
        }
        LocalDate date;
        try {
            date = LocalDate.parse(rawDate);
        } catch (DateTimeParseException ex) {
            throw unavailable(ex);
        }
        if (date.getYear() != year) {
            throw unavailable(null);
        }
        return date;
    }

    private boolean isAddedByApplication(LocalDate date, int year) {
        return date.equals(LocalDate.of(year, 12, 24)) || date.equals(LocalDate.of(year, 12, 31));
    }

    private boolean hasFixedHolidays(Map<LocalDate, String> dates, int year) {
        return dates.containsKey(LocalDate.of(year, 1, 1))
                && dates.containsKey(LocalDate.of(year, 1, 6))
                && dates.containsKey(LocalDate.of(year, 5, 1))
                && dates.containsKey(LocalDate.of(year, 10, 3))
                && dates.containsKey(LocalDate.of(year, 11, 1))
                && dates.containsKey(LocalDate.of(year, 12, 25))
                && dates.containsKey(LocalDate.of(year, 12, 26))
                && (year != 2017 || dates.containsKey(LocalDate.of(year, 10, 31)));
    }

    // Liefert einen einheitlichen Fehler, wenn keine verlässlichen Feiertagsdaten von der externen API verfügbar sind
    private ResponseStatusException unavailable(Throwable cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Public holiday data is temporarily unavailable or incomplete.", cause);
    }
}
