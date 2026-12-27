package de.hse.provacasy.unit.absence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceMapper;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceService;
import de.hse.provacasy.absence.AbsenceStatus;
import de.hse.provacasy.exception.ConflictException;
import de.hse.provacasy.exception.ResourceNotFoundException;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserService;

class AbsenceDeleteServiceTest {

    private final AbsenceRepository repository =
            mock(AbsenceRepository.class);

    private final AbsenceMapper mapper =
            mock(AbsenceMapper.class);

    private final UserService userService =
            mock(UserService.class);

    private final AbsenceService service =
            new AbsenceService(repository, mapper, userService, mock(ApplicationEventPublisher.class));

    private static final Long ABSENCE_ID = 42L;

    private final UUID currentUserId = UUID.randomUUID();
    private final UUID otherUserId = UUID.randomUUID();

    private final User currentUser = new User(
            currentUserId,
            "Max",
            "Mustermann",
            "max@example.com"
    );

    private final User otherUser = new User(
            otherUserId,
            "Anna",
            "Musterfrau",
            "anna@example.com"
    );

    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void deletesOwnOpen(String role) {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.OPEN);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        service.deleteAbsence(
                ABSENCE_ID, authentication(role));

        verify(repository).delete(absence);
        verify(repository).flush();

        verifyNoInteractions(mapper, userService);
    }

    @Test
    void professorCannotDeleteOthers() {

        Absence absence = existingAbsence(
                otherUser, AbsenceStatus.OPEN);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication("PROFESSOR");

        assertThrows(
                AccessDeniedException.class,
                () -> service.deleteAbsence(
                        ABSENCE_ID, auth)
        );

        verify(repository, never())
                .delete(any(Absence.class));

        verify(repository, never()).flush();
    }

    // Sekretariat und Dekanat dürfen Einträge anderer löschen, egal in welchem Status
    @ParameterizedTest
    @CsvSource({
        "SECRETARIAT, OPEN", "SECRETARIAT, APPROVED", "SECRETARIAT, REJECTED",
        "DEAN, OPEN", "DEAN, APPROVED", "DEAN, REJECTED"
    })
    void secretariatAndDeanDeleteOthers(
            String role, AbsenceStatus status) {

        Absence absence = existingAbsence(otherUser, status);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        service.deleteAbsence(ABSENCE_ID, authentication(role));

        verify(repository).delete(absence);
        verify(repository).flush();
    }

    // Ein genehmigter Eintrag ist nicht mehr offen: Konflikt mit dem Status (409)
    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void ownApprovedNotDeletable(String role) {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.APPROVED);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication(role);

        assertThrows(
                ConflictException.class,
                () -> service.deleteAbsence(
                        ABSENCE_ID,
                        auth)
        );

        verify(repository, never())
                .delete(any(Absence.class));

        verify(repository, never()).flush();
    }

    // Abgelehnte Einträge löscht die betroffene Person, nachdem sie die Ablehnung gesehen hat
    @Test
    void deletesOwnRejected() {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.REJECTED);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        service.deleteAbsence(ABSENCE_ID, authentication("PROFESSOR"));

        verify(repository).delete(absence);
        verify(repository).flush();
    }

    @Test
    void unknownAbsenceNotFound() {

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.empty());

        var auth = authentication("PROFESSOR");

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.deleteAbsence(
                        ABSENCE_ID,
                        auth)
        );

        verify(repository, never())
                .delete(any(Absence.class));

        verify(repository, never()).flush();

        verifyNoInteractions(mapper, userService);
    }

    private Absence existingAbsence(
            User owner, AbsenceStatus status) {

        return new Absence(
                owner,
                owner,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4),
                "Vacation",
                status
        );
    }

    private JwtAuthenticationToken authentication(String role) {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(currentUserId.toString())
                .claim("given_name", "Max")
                .claim("family_name", "Mustermann")
                .claim("email", "max@example.com")
                .build();

        return new JwtAuthenticationToken(
                jwt,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))
        );
    }
}