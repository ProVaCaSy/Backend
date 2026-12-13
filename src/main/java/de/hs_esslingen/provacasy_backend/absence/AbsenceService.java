package de.hs_esslingen.provacasy_backend.absence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hs_esslingen.provacasy_backend.dto.AbsenceCreateRequest;
import de.hs_esslingen.provacasy_backend.dto.AbsenceUpdateRequest;
import de.hs_esslingen.provacasy_backend.exception.AbsenceOverlapException;
import de.hs_esslingen.provacasy_backend.exception.ConflictException;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.exception.ResourceNotFoundException;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserService;

/**
 * Enthält die Geschäftslogik der Abwesenheitsverwaltung.
 * Prüft Datumsbereiche, Eigentümerschaft, Fachrollen,
 * Genehmigungsstatus und zeitliche Überschneidungen.
 * Verwaltet die Speicherung und Umwandlung in API-DTOs.
 */
@Service
public class AbsenceService {

    private final AbsenceRepository absenceRepository;
    private final AbsenceMapper absenceMapper;
    private final UserService userService;

    public AbsenceService(
            AbsenceRepository absenceRepository,
            AbsenceMapper absenceMapper,
            UserService userService) {

        this.absenceRepository = absenceRepository;
        this.absenceMapper = absenceMapper;
        this.userService = userService;
    }

    // GET: Abwesenheiten laden, die in den angegebenen Zeitraum fallen
    @Transactional(readOnly = true)
    public List<de.hs_esslingen.provacasy_backend.dto.Absence>
            listAbsences(
                    LocalDate from,
                    LocalDate to,
                    de.hs_esslingen.provacasy_backend.dto.AbsenceStatus status) {

        validateDateRange(from, to);

        List<Absence> absences;

        if (status == null) {

            absences = absenceRepository.findInPeriod(from, to);

        } else {
        // OpenAPI-Enum in den internen Datenbank-Enum umwandeln
            AbsenceStatus entityStatus =
                    AbsenceStatus.valueOf(status.name());

            absences = absenceRepository.findInPeriodWithStatus(
                    from, to, entityStatus);
        }
        // Datenbank-Entities nicht direkt an das Frontend weitergeben
        return absenceMapper.toDtoList(absences);
    }

    // POST: Abwesenheit erstellen
    @Transactional
    public de.hs_esslingen.provacasy_backend.dto.Absence createAbsence(
            AbsenceCreateRequest request,
            JwtAuthenticationToken authentication) {

        // Ungültige Datumsbereiche vor der Verarbeitung ablehnen
        validateDateRange(
                request.getStartDate(),
                request.getEndDate()
        );

        // Identität des Erstellers ausschließlich aus dem geprüften JWT beziehen
        UUID currentUserId = UUID.fromString(
                authentication.getToken().getSubject()
        );

        // Ohne übergebene User-ID wird ein eigener Antrag erstellt
        UUID affectedUserId = request.getUserId() == null
                ? currentUserId
                : request.getUserId();

        boolean isOwnAbsence =
                currentUserId.equals(affectedUserId);

        // Nur eigene Abwesenheiten dürfen von Professoren erstellt werden
        if (!isOwnAbsence && !hasManagementRole(authentication)) {

            throw new AccessDeniedException(
                    "You may only create absences for yourself."
            );
        }

        // Sicherstellen, dass der Ersteller lokal vorhanden ist
        User currentUser = userService.syncCurrentUser(
                authentication.getToken()
        );

        // Bei eigenen Anträgen dieselbe User-Entity wiederverwenden.
        // Bei fremden Anträgen die betroffene Person laden
        User affectedUser = isOwnAbsence
                ? currentUser
                : userService.findById(affectedUserId);

        // Überlappende, nicht abgelehnte Abwesenheiten derselben Person verhindern
        if (absenceRepository.existsOverlap(
                affectedUser,
                request.getStartDate(),
                request.getEndDate())) {

            throw new AbsenceOverlapException(
                    "The absence overlaps with an existing absence."
            );
        }

        // Eigene Anträge müssen genehmigt werden.
        // Berechtigte fremde Einträge sind direkt genehmigt
        AbsenceStatus status = isOwnAbsence
                ? AbsenceStatus.OPEN
                : AbsenceStatus.APPROVED;

        // Neue Entity mit Ersteller, betroffener Person und Status erzeugen
        Absence absence = new Absence(
                affectedUser,
                currentUser,
                request.getStartDate(),
                request.getEndDate(),
                request.getTitle(),
                status
        );

        // Änderungen sofort mit PostgreSQL synchronisieren, damit Datenbank-Constraints vor der DTO-Erzeugung geprüft werden
        Absence savedAbsence =
                absenceRepository.saveAndFlush(absence);

        return absenceMapper.toDto(savedAbsence);
    }

    // PUT: Abwesenheit bearbeiten
    @Transactional
    public de.hs_esslingen.provacasy_backend.dto.Absence updateAbsence(
            Long id,
            AbsenceUpdateRequest request,
            JwtAuthenticationToken authentication) {

        validateDateRange(
                request.getStartDate(),
                request.getEndDate()
        );

        // Vorhandenen Eintrag laden und Bearbeitungsberechtigung prüfen
        Absence absence = findAbsenceById(id);

        validateModificationPermission(
                absence, authentication);

        // Überlappende Abwesenheiten verhindern
        if (absenceRepository.existsOverlapExcluding(
                absence.getUser(),
                request.getStartDate(),
                request.getEndDate(),
                id)) {

            throw new AbsenceOverlapException(
                    "The absence overlaps with an existing absence."
            );
        }

        User currentUser = userService.syncCurrentUser(
                authentication.getToken()
        );

        // Nur die fachlich editierbaren Felder verändern
        absence.setStartDate(request.getStartDate());
        absence.setEndDate(request.getEndDate());
        absence.setTitle(request.getTitle());

        // Ändernden Benutzer und Änderungszeitpunkt dokumentieren
        absence.markUpdated(currentUser);

        // Änderungen sofort mit PostgreSQL synchronisieren, damit Datenbank-Constraints vor der DTO-Erzeugung geprüft werden
        Absence updatedAbsence =
                absenceRepository.saveAndFlush(absence);

        return absenceMapper.toDto(updatedAbsence);
    }

    // DELETE: Abwesenheit löschen
    @Transactional
    public void deleteAbsence(
            Long id,
            JwtAuthenticationToken authentication) {

        Absence absence = findAbsenceById(id);

        UUID currentUserId = UUID.fromString(
                authentication.getToken().getSubject()
        );

        boolean isOwnAbsence =
                currentUserId.equals(absence.getUser().getId());

        // Eigene Abwesenheiten dürfen nur gelöscht werden,solange sie nicht genehmigt wurden
        if (isOwnAbsence) {

            if (absence.getStatus() == AbsenceStatus.APPROVED) {

                throw new ConflictException(
                        "Approved absences can no longer be deleted."
                );
            }
        // Fremde Abwesenheiten dürfen nur Managementrollen löschen
        } else if (!hasManagementRole(authentication)) {

            // Other users' absences: only secretariat and dean
            throw new AccessDeniedException(
                    "You may only delete your own absences."
            );
        }

        // Löschoperation ausführen und Datenbankänderungen synchronisieren
        absenceRepository.delete(absence);
        absenceRepository.flush();
    }
    
    // POST approve: the dean approves an open absence (role check in the controller).
    // Anything that is no longer open cannot be approved again (409).
    @Transactional
    public de.hs_esslingen.provacasy_backend.dto.Absence approveAbsence(
            Long id,
            JwtAuthenticationToken authentication) {

        Absence absence = findAbsenceById(id);

        if (absence.getStatus() != AbsenceStatus.OPEN) {

            throw new ConflictException(
                    "Only open absences can be approved."
            );
        }

        return decide(absence, AbsenceStatus.APPROVED, authentication);
    }

    // POST reject: open absences and, afterwards, already approved ones may be
    // rejected. A rejected absence no longer blocks the period (see constraint).
    @Transactional
    public de.hs_esslingen.provacasy_backend.dto.Absence rejectAbsence(
            Long id,
            JwtAuthenticationToken authentication) {

        Absence absence = findAbsenceById(id);

        if (absence.getStatus() == AbsenceStatus.REJECTED) {

            throw new ConflictException(
                    "The absence has already been rejected."
            );
        }

        return decide(absence, AbsenceStatus.REJECTED, authentication);
    }

    // POST approve-all: approves every open absence in one transaction
    @Transactional
    public List<de.hs_esslingen.provacasy_backend.dto.Absence>
            approveAllAbsences(JwtAuthenticationToken authentication) {

        List<Absence> openAbsences =
                absenceRepository.findByStatusOrderByStartDateAsc(
                        AbsenceStatus.OPEN);

        if (openAbsences.isEmpty()) {
            return List.of();
        }

        User dean = userService.syncCurrentUser(
                authentication.getToken()
        );

        for (Absence absence : openAbsences) {
            absence.setStatus(AbsenceStatus.APPROVED);
            absence.markUpdated(dean);
        }

        return absenceMapper.toDtoList(
                absenceRepository.saveAllAndFlush(openAbsences)
        );
    }

    // Shared part of approve and reject: set the new status and record who
    // decided. Hibernate increments the version (later the ICS SEQUENCE).
    private de.hs_esslingen.provacasy_backend.dto.Absence decide(
            Absence absence,
            AbsenceStatus newStatus,
            JwtAuthenticationToken authentication) {

        User dean = userService.syncCurrentUser(
                authentication.getToken()
        );

        absence.setStatus(newStatus);
        absence.markUpdated(dean);

        return absenceMapper.toDto(
                absenceRepository.saveAndFlush(absence)
        );
    }

    // Load absence or return HTTP 404 through exception handler
    private Absence findAbsenceById(Long id) {

        return absenceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Absence with ID " + id + " was not found."
                ));
    }

    // Shared permission check for modifying absences
    private void validateModificationPermission(
            Absence absence,
            JwtAuthenticationToken authentication) {

        UUID currentUserId = UUID.fromString(
                authentication.getToken().getSubject()
        );

        boolean isOwnAbsence =
                currentUserId.equals(absence.getUser().getId());

        // Own absences can only be modified while OPEN.
        // Not open anymore is a state conflict (409), not a missing right (403).
        if (isOwnAbsence) {

            if (absence.getStatus() != AbsenceStatus.OPEN) {

                throw new ConflictException(
                        "Only open absences may be modified."
                );
            }

            return;
        }

        // Only management roles may modify other users' absences
        if (!hasManagementRole(authentication)) {

            throw new AccessDeniedException(
                    "You may only modify your own absences."
            );
        }

        // Rejected absences must not be modified
        if (absence.getStatus() == AbsenceStatus.REJECTED) {

            throw new ConflictException(
                    "Rejected absences cannot be modified."
            );
        }
    }

    // Prüft, ob der authentifizierte Benutzer eine der beiden Managementrollen besitzt
    private boolean hasManagementRole(
            JwtAuthenticationToken authentication) {

        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_SECRETARIAT")
                        || authority.getAuthority().equals("ROLE_DEAN"));
    }

    // Prüft einen inklusiven Datumsbereich.
    // Gleiche Start- und Enddaten erlauben eintägige Abwesenheiten
    private void validateDateRange(LocalDate from, LocalDate to) {

        if (from == null || to == null) {

            throw new InvalidRequestException(
                    "Start date and end date are required."
            );
        }

        if (to.isBefore(from)) {

            throw new InvalidRequestException(
                    "End date must not be before start date."
            );
        }
    }
}