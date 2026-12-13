package de.hs_esslingen.provacasy_backend.holiday;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.hs_esslingen.provacasy_backend.api.PublicHolidaysApi;

/**
 * REST-Controller für die Feiertage eines Kalenderjahres.
 * Stellt Feiertagsinformationen für die Kalenderansicht bereit.
 */
@RestController
@RequestMapping("/api")
public class PublicHolidayController implements PublicHolidaysApi {

    private final PublicHolidayService service;
    private final PublicHolidayMapper mapper;

    public PublicHolidayController(PublicHolidayService service, PublicHolidayMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    // Feiertage des gewünschten Jahres laden und in DTOs umwandeln
    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<List<de.hs_esslingen.provacasy_backend.dto.PublicHoliday>> listPublicHolidays(Integer year) {
        return ResponseEntity.ok(service.getHolidays(PublicHolidayService.resolveYear(year)).stream()
                .map(mapper::toCachedDto).toList());
    }
}
