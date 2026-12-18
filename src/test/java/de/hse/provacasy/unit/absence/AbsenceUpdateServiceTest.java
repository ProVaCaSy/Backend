package de.hse.provacasy.unit.absence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
import de.hse.provacasy.dto.AbsenceDTO;
import de.hse.provacasy.dto.AbsenceUpdateRequestDTO;
import de.hse.provacasy.exception.AbsenceOverlapException;
import de.hse.provacasy.exception.ConflictException;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.exception.ResourceNotFoundException;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserService;

class AbsenceUpdateServiceTest {

    private final AbsenceRepository repository =
            mock(AbsenceRepository.class);

    private final AbsenceMapper mapper =
            mock(AbsenceMapper.class);

    private final UserService userService =
            mock(UserService.class);

    private final AbsenceService service =
            new AbsenceService(repository, mapper, userService);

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

    private final LocalDate startDate =
            LocalDate.of(2026, 12, 1);

    private final LocalDate endDate =
            LocalDate.of(2026, 12, 4);

    private final LocalDate newEndDate =
            LocalDate.of(2026, 12, 7);

    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void shouldUpdateOwnOpenAbsence(String role) {

        var authentication = authentication(role);
        var request = updateRequest();

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.OPEN);

        prepareSuccessfulUpdate(absence, authentication);

        var dto = new AbsenceDTO();

        when(mapper.toDto(absence)).thenReturn(dto);

        var result = service.updateAbsence(
                ABSENCE_ID, request, authentication);

        assertEquals(startDate, absence.getStartDate());
        assertEquals(newEndDate, absence.getEndDate());
        assertEquals("Updated vacation", absence.getTitle());

        assertEquals(AbsenceStatus.OPEN, absence.getStatus());
        assertSame(currentUser, absence.getUser());
        assertSame(currentUser, absence.getCreatedFrom());

        assertSame(currentUser, absence.getUpdatedFrom());
        assertNotNull(absence.getUpdatedAt());
        assertSame(dto, result);

        verify(repository).existsOverlapExcluding(
                currentUser, startDate, newEndDate, ABSENCE_ID);

        verify(repository).saveAndFlush(absence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SECRETARIAT", "DEAN"
    })
    void shouldUpdateOtherUsersOpenAbsence(String role) {

        var authentication = authentication(role);

        Absence absence = existingAbsence(
                otherUser, AbsenceStatus.OPEN);

        prepareSuccessfulUpdate(absence, authentication);

        service.updateAbsence(
                ABSENCE_ID, updateRequest(), authentication);

        assertSame(otherUser, absence.getUser());
        assertSame(otherUser, absence.getCreatedFrom());
        assertSame(currentUser, absence.getUpdatedFrom());
        assertEquals(AbsenceStatus.OPEN, absence.getStatus());
        assertEquals(newEndDate, absence.getEndDate());

        verify(repository).saveAndFlush(absence);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SECRETARIAT", "DEAN"
    })
    void shouldUpdateOtherUsersApprovedAbsence(String role) {

        var authentication = authentication(role);

        Absence absence = existingAbsence(
                otherUser, AbsenceStatus.APPROVED);

        prepareSuccessfulUpdate(absence, authentication);

        service.updateAbsence(
                ABSENCE_ID, updateRequest(), authentication);

        assertEquals(
                AbsenceStatus.APPROVED, absence.getStatus());

        assertSame(otherUser, absence.getUser());
        assertSame(currentUser, absence.getUpdatedFrom());
        assertEquals(newEndDate, absence.getEndDate());

        verify(repository).saveAndFlush(absence);
    }

    @Test
    void shouldRejectProfessorUpdatingOtherUsersAbsence() {

        Absence absence = existingAbsence(
                otherUser, AbsenceStatus.OPEN);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication("PROFESSOR");
        var request = updateRequest();

        assertThrows(
                AccessDeniedException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verify(repository, never())
                .saveAndFlush(any(Absence.class));

        verifyNoInteractions(mapper, userService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void shouldRejectUpdatingOwnApprovedAbsence(String role) {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.APPROVED);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication(role);
        var request = updateRequest();

        assertThrows(
                ConflictException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verify(repository, never())
                .saveAndFlush(any(Absence.class));

        verifyNoInteractions(mapper, userService);
    }

    @Test
    void shouldRejectUpdatingOwnRejectedAbsence() {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.REJECTED);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication("PROFESSOR");
        var request = updateRequest();

        assertThrows(
                ConflictException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verify(repository, never())
                .saveAndFlush(any(Absence.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SECRETARIAT", "DEAN"
    })
    void shouldRejectUpdatingOtherUsersRejectedAbsence(
            String role) {

        Absence absence = existingAbsence(
                otherUser, AbsenceStatus.REJECTED);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        var auth = authentication(role);
        var request = updateRequest();

        assertThrows(
                ConflictException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verify(repository, never())
                .saveAndFlush(any(Absence.class));
    }

    @Test
    void shouldRejectOverlappingUpdate() {

        Absence absence = existingAbsence(
                currentUser, AbsenceStatus.OPEN);

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        when(repository.existsOverlapExcluding(
                currentUser,
                startDate,
                newEndDate,
                ABSENCE_ID))
                .thenReturn(true);

        var auth = authentication("PROFESSOR");
        var request = updateRequest();

        assertThrows(
                AbsenceOverlapException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        assertEquals(endDate, absence.getEndDate());
        assertNull(absence.getUpdatedAt());

        verify(repository, never())
                .saveAndFlush(any(Absence.class));

        verifyNoInteractions(mapper, userService);
    }

    @Test
    void shouldRejectInvalidDateRange() {

        var request = updateRequest();
        request.setEndDate(startDate.minusDays(1));

        var auth = authentication("PROFESSOR");

        assertThrows(
                InvalidRequestException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verifyNoInteractions(repository, mapper, userService);
    }

    @Test
    void shouldRejectUnknownAbsence() {

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.empty());

        var auth = authentication("PROFESSOR");
        var request = updateRequest();

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.updateAbsence(
                        ABSENCE_ID,
                        request,
                        auth)
        );

        verify(repository, never())
                .saveAndFlush(any(Absence.class));

        verifyNoInteractions(mapper, userService);
    }

    private Absence existingAbsence(
            User owner, AbsenceStatus status) {

        return new Absence(
                owner,
                owner,
                startDate,
                endDate,
                "Vacation",
                status
        );
    }

    private AbsenceUpdateRequestDTO updateRequest() {

        AbsenceUpdateRequestDTO request = new AbsenceUpdateRequestDTO();

        request.setStartDate(startDate);
        request.setEndDate(newEndDate);
        request.setTitle("Updated vacation");

        return request;
    }

    private void prepareSuccessfulUpdate(
            Absence absence,
            JwtAuthenticationToken authentication) {

        when(repository.findById(ABSENCE_ID))
                .thenReturn(Optional.of(absence));

        when(userService.syncCurrentUser(
                authentication.getToken()))
                .thenReturn(currentUser);

        when(repository.saveAndFlush(absence))
                .thenReturn(absence);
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
