package de.hs_esslingen.provacasy_backend.absence;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.hs_esslingen.provacasy_backend.api.AbsencesApi;
import de.hs_esslingen.provacasy_backend.dto.Absence;
import de.hs_esslingen.provacasy_backend.dto.AbsenceStatus;
import de.hs_esslingen.provacasy_backend.dto.AbsenceCreateRequest;
import de.hs_esslingen.provacasy_backend.dto.AbsenceUpdateRequest;

/**
 * REST-Controller für die Verwaltung von Abwesenheiten.
 * Implementiert die aus OpenAPI generierten Endpunkte,
 * überprüft die erforderlichen Fachrollen und delegiert
 * die Geschäftslogik an den AbsenceService.
 */
@RestController
@RequestMapping("/api")
public class AbsenceController implements AbsencesApi {

    private final AbsenceService absenceService;

    public AbsenceController(AbsenceService absenceService) {
        this.absenceService = absenceService;
    }

    // GET: Abwesenheiten eines Zeitraums abrufen, optional gefiltert nach ihrem Genehmigungsstatus
    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<List<Absence>> listAbsences(
            LocalDate from,
            LocalDate to,
            AbsenceStatus status) {

        return ResponseEntity.ok(
                absenceService.listAbsences(from, to, status)
        );
    }

    // POST: Abwesenheit erstellen
    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<Absence> createAbsence(
            AbsenceCreateRequest request) {

        // Aktuelle Benutzeridentität für die fachlichen Prüfungen abrufen
        JwtAuthenticationToken authentication =
                getCurrentAuthentication();

        // Erstellung vollständig an den Service delegieren
        Absence createdAbsence =
                absenceService.createAbsence(request, authentication);

        // URI der neu erstellten Ressource bestimmen
        URI location = URI.create(
                "/api/absences/" + createdAbsence.getId()
        );

        // HTTP 201 mit Location-Header und erstelltem DTO zurückgeben
        return ResponseEntity
                .created(location)
                .body(createdAbsence);
    }

    // PUT: Abwesenheit bearbeiten
    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<Absence> updateAbsence(
            Long id,
            AbsenceUpdateRequest request) {

        JwtAuthenticationToken authentication =
                getCurrentAuthentication();

        Absence updatedAbsence =
                absenceService.updateAbsence(
                        id, request, authentication);

        return ResponseEntity.ok(updatedAbsence);
    }

    // DELETE: Abwesenheit löschen
    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<Void> deleteAbsence(Long id) {

        JwtAuthenticationToken authentication =
                getCurrentAuthentication();

        absenceService.deleteAbsence(id, authentication);

        return ResponseEntity.noContent().build();
    }

    // POST: Abwesenheit genehmigen
    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<Absence> approveAbsence(Long id) {

        return ResponseEntity.ok(
                absenceService.approveAbsence(
                        id, getCurrentAuthentication())
        );
    }

    // POST: Abwesenheit ablehnen
    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<Absence> rejectAbsence(Long id) {

        return ResponseEntity.ok(
                absenceService.rejectAbsence(
                        id, getCurrentAuthentication())
        );
    }

    // POST: Alle Abwesenheiten genehmigen
    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<List<Absence>> approveAllAbsences() {

        return ResponseEntity.ok(
                absenceService.approveAllAbsences(
                        getCurrentAuthentication())
        );
    }

    // GET: Download ICS file
    @Override
    public ResponseEntity<String> downloadAbsenceIcs(Long id) {

        throw notImplemented();
    }

    // Keycloak-Authentifizierungstoken des aktuell angemeldeten Benutzers abrufen
    private JwtAuthenticationToken getCurrentAuthentication() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "No authenticated user"
            );
        }

        return jwtAuth;
    }

    private ResponseStatusException notImplemented() {

        return new ResponseStatusException(
                HttpStatus.NOT_IMPLEMENTED,
                "This operation is not implemented yet."
        );
    }
}