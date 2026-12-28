package de.hse.provacasy.absence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hse.provacasy.dto.AbsenceCreateRequestDTO;
import de.hse.provacasy.dto.AbsenceDTO;
import de.hse.provacasy.dto.AbsenceStatusDTO;
import de.hse.provacasy.dto.AbsenceUpdateRequestDTO;
import de.hse.provacasy.exception.AbsenceOverlapException;
import de.hse.provacasy.exception.ConflictException;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.exception.ResourceNotFoundException;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserService;

@Service
public class AbsenceService {
    private final AbsenceRepository absenceRepository;
    private final AbsenceMapper absenceMapper;
    private final UserService userService;
    private final ApplicationEventPublisher events;

    public AbsenceService(
            AbsenceRepository absenceRepository,
            AbsenceMapper absenceMapper,
            UserService userService,
            ApplicationEventPublisher events) {
        this.absenceRepository = absenceRepository;
        this.absenceMapper = absenceMapper;
        this.userService = userService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AbsenceDTO> listAbsences(LocalDate from, LocalDate to, AbsenceStatusDTO status) {
        validateDateRange(from, to);

        List<Absence> absences;

        if (status == null) {
            absences = absenceRepository.findInPeriod(from, to);

        } else {
            AbsenceStatus entityStatus =
                    AbsenceStatus.valueOf(status.name());

            absences = absenceRepository.findInPeriodWithStatus(
                    from, to, entityStatus);
        }
        return absenceMapper.toDtoList(absences);
    }

    @Transactional
    public AbsenceDTO createAbsence(
            AbsenceCreateRequestDTO request,
            JwtAuthenticationToken authentication) {
        validateDateRange(
                request.getStartDate(),
                request.getEndDate()
        );

        UUID currentUserId = UUID.fromString(
                authentication.getToken().getSubject()
        );

        UUID affectedUserId = request.getUserId() == null
                ? currentUserId
                : request.getUserId();

        boolean isOwnAbsence =
                currentUserId.equals(affectedUserId);

        if (!isOwnAbsence && !hasManagementRole(authentication)) {
            throw new AccessDeniedException(
                    "You may only create absences for yourself."
            );
        }

        User currentUser = userService.syncCurrentUser(
                authentication.getToken()
        );

        User affectedUser = isOwnAbsence
                ? currentUser
                : userService.findById(affectedUserId);

        if (absenceRepository.existsOverlap(
                affectedUser,
                request.getStartDate(),
                request.getEndDate())) {
            throw new AbsenceOverlapException(
                    "The absence overlaps with an existing absence."
            );
        }

        AbsenceStatus status = isOwnAbsence
                ? AbsenceStatus.OPEN
                : AbsenceStatus.APPROVED;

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

        events.publishEvent(AbsenceMail.created(savedAbsence));
        return absenceMapper.toDto(savedAbsence);
    }

    @Transactional
    public AbsenceDTO updateAbsence(
            Long id,
            AbsenceUpdateRequestDTO request,
            JwtAuthenticationToken authentication) {
        validateDateRange(
                request.getStartDate(),
                request.getEndDate()
        );

        Absence absence = findAbsenceById(id);

        validateModificationPermission(
                absence, authentication);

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

        absence.setStartDate(request.getStartDate());
        absence.setEndDate(request.getEndDate());
        absence.setTitle(request.getTitle());

        absence.markUpdated(currentUser);

        // Änderungen sofort mit PostgreSQL synchronisieren, damit Datenbank-Constraints vor der DTO-Erzeugung geprüft werden
        Absence updatedAbsence =
                absenceRepository.saveAndFlush(absence);

        return absenceMapper.toDto(updatedAbsence);
    }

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

        if (isOwnAbsence) {
            if (absence.getStatus() == AbsenceStatus.APPROVED) {
                throw new ConflictException(
                        "Approved absences can no longer be deleted."
                );
            }
        } else if (!hasManagementRole(authentication)) {
            throw new AccessDeniedException(
                    "You may only delete your own absences."
            );
        }

        AbsenceMail notification = AbsenceMail.deleted(absence);
        absenceRepository.delete(absence);
        absenceRepository.flush();
        events.publishEvent(notification);
    }
    
    @Transactional
    public AbsenceDTO approveAbsence(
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

    @Transactional
    public AbsenceDTO rejectAbsence(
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

    @Transactional
    public List<AbsenceDTO> approveAllAbsences(JwtAuthenticationToken authentication) {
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

    private AbsenceDTO decide(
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

    private Absence findAbsenceById(Long id) {
        return absenceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Absence with ID " + id + " was not found."
                ));
    }

    private void validateModificationPermission(
            Absence absence,
            JwtAuthenticationToken authentication) {
        UUID currentUserId = UUID.fromString(
                authentication.getToken().getSubject()
        );

        boolean isOwnAbsence =
                currentUserId.equals(absence.getUser().getId());

        if (isOwnAbsence) {
            if (absence.getStatus() != AbsenceStatus.OPEN) {
                throw new ConflictException(
                        "Only open absences may be modified."
                );
            }

            return;
        }

        if (!hasManagementRole(authentication)) {
            throw new AccessDeniedException(
                    "You may only modify your own absences."
            );
        }

        if (absence.getStatus() == AbsenceStatus.REJECTED) {
            throw new ConflictException(
                    "Rejected absences cannot be modified."
            );
        }
    }

    private boolean hasManagementRole(
            JwtAuthenticationToken authentication) {
        return authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_SECRETARIAT")
                        || authority.getAuthority().equals("ROLE_DEAN"));
    }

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