package de.hse.provacasy.absence;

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

import de.hse.provacasy.api.AbsencesApi;
import de.hse.provacasy.dto.AbsenceCreateRequestDTO;
import de.hse.provacasy.dto.AbsenceDTO;
import de.hse.provacasy.dto.AbsenceStatusDTO;
import de.hse.provacasy.dto.AbsenceUpdateRequestDTO;

@RestController
@RequestMapping("/api")
public class AbsenceController implements AbsencesApi {
    private final AbsenceService absenceService;

    public AbsenceController(AbsenceService absenceService) {
        this.absenceService = absenceService;
    }

    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<List<AbsenceDTO>> listAbsences(LocalDate from, LocalDate to, AbsenceStatusDTO status) {
        return ResponseEntity.ok(absenceService.listAbsences(from, to, status));
    }

    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<AbsenceDTO> createAbsence(AbsenceCreateRequestDTO request) {
        AbsenceDTO created = absenceService.createAbsence(request, getCurrentAuthentication());
        URI location = URI.create("/api/absences/" + created.getId());
        return ResponseEntity.created(location).body(created);
    }

    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<AbsenceDTO> updateAbsence(Long id, AbsenceUpdateRequestDTO request) {
        return ResponseEntity.ok(absenceService.updateAbsence(id, request, getCurrentAuthentication()));
    }

    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<Void> deleteAbsence(Long id) {
        absenceService.deleteAbsence(id, getCurrentAuthentication());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<AbsenceDTO> approveAbsence(Long id) {
        return ResponseEntity.ok(absenceService.approveAbsence(id, getCurrentAuthentication()));
    }

    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<AbsenceDTO> rejectAbsence(Long id) {
        return ResponseEntity.ok(absenceService.rejectAbsence(id, getCurrentAuthentication()));
    }

    @Override
    @PreAuthorize("hasRole('DEAN')")
    public ResponseEntity<List<AbsenceDTO>> approveAllAbsences() {
        return ResponseEntity.ok(absenceService.approveAllAbsences(getCurrentAuthentication()));
    }

    @Override
    public ResponseEntity<String> downloadAbsenceIcs(Long id) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "This operation is not implemented yet.");
    }

    private JwtAuthenticationToken getCurrentAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No authenticated user");
        }

        return jwtAuth;
    }
}
