package de.hse.provacasy.unit.absence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceMapper;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceService;
import de.hse.provacasy.absence.AbsenceStatus;
import de.hse.provacasy.dto.AbsenceDTO;
import de.hse.provacasy.exception.ConflictException;
import de.hse.provacasy.exception.ResourceNotFoundException;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserService;

// Unit Test für Genehmigen und Ablehnen (POST /absences/{id}/approve, /reject, /approve-all).
// Ohne Spring: Repository, Mapper und UserService sind Mocks.
class AbsenceDecisionServiceTest {

    private static final Long ABSENCE_ID = 42L;

    private final AbsenceRepository repository = mock(AbsenceRepository.class);
    private final AbsenceMapper mapper = mock(AbsenceMapper.class);
    private final UserService userService = mock(UserService.class);
    private final AbsenceService service = new AbsenceService(repository, mapper, userService);

    private final User dean = new User(UUID.randomUUID(), "Daniel", "Decker", "dekanat@example.com");
    private final User professor = new User(UUID.randomUUID(), "Paul", "Albrecht", "prof@example.com");

    @Test
    void approveShouldSetStatusAndRememberTheDean() {
        Absence absence = existing(AbsenceStatus.OPEN);
        var dto = new AbsenceDTO();
        var auth = deanAuthentication();
        when(repository.findById(ABSENCE_ID)).thenReturn(Optional.of(absence));
        when(userService.syncCurrentUser(any())).thenReturn(dean);
        when(repository.saveAndFlush(absence)).thenReturn(absence);
        when(mapper.toDto(absence)).thenReturn(dto);

        var result = service.approveAbsence(ABSENCE_ID, auth);

        assertSame(dto, result);
        assertEquals(AbsenceStatus.APPROVED, absence.getStatus());
        // Wer entschieden hat, steht in updated_from (für die Nachvollziehbarkeit)
        assertSame(dean, absence.getUpdatedFrom());
    }

    // Ein Antrag, der nicht mehr offen ist, kann nicht erneut genehmigt werden (409)
    @ParameterizedTest
    @EnumSource(value = AbsenceStatus.class, names = { "APPROVED", "REJECTED" })
    void approveShouldRejectAbsenceThatIsNotOpen(AbsenceStatus status) {
        when(repository.findById(ABSENCE_ID)).thenReturn(Optional.of(existing(status)));
        var auth = deanAuthentication();

        assertThrows(ConflictException.class, () -> service.approveAbsence(ABSENCE_ID, auth));

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(userService, mapper);
    }

    // Offene und nachträglich auch genehmigte Einträge können abgelehnt werden
    @ParameterizedTest
    @EnumSource(value = AbsenceStatus.class, names = { "OPEN", "APPROVED" })
    void rejectShouldSetStatusRejected(AbsenceStatus status) {
        Absence absence = existing(status);
        var auth = deanAuthentication();
        when(repository.findById(ABSENCE_ID)).thenReturn(Optional.of(absence));
        when(userService.syncCurrentUser(any())).thenReturn(dean);
        when(repository.saveAndFlush(absence)).thenReturn(absence);

        service.rejectAbsence(ABSENCE_ID, auth);

        assertEquals(AbsenceStatus.REJECTED, absence.getStatus());
        assertSame(dean, absence.getUpdatedFrom());
        verify(repository).saveAndFlush(absence);
    }

    @Test
    void rejectShouldNotRejectTwice() {
        when(repository.findById(ABSENCE_ID)).thenReturn(Optional.of(existing(AbsenceStatus.REJECTED)));
        var auth = deanAuthentication();

        assertThrows(ConflictException.class, () -> service.rejectAbsence(ABSENCE_ID, auth));

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void decisionOnUnknownAbsenceShouldReturn404() {
        when(repository.findById(ABSENCE_ID)).thenReturn(Optional.empty());
        var auth = deanAuthentication();

        assertThrows(ResourceNotFoundException.class, () -> service.approveAbsence(ABSENCE_ID, auth));
        assertThrows(ResourceNotFoundException.class, () -> service.rejectAbsence(ABSENCE_ID, auth));
    }

    @Test
    void approveAllShouldApproveEveryOpenAbsence() {
        Absence first = existing(AbsenceStatus.OPEN);
        Absence second = existing(AbsenceStatus.OPEN);
        List<Absence> open = List.of(first, second);
        var auth = deanAuthentication();
        when(repository.findByStatusOrderByStartDateAsc(AbsenceStatus.OPEN)).thenReturn(open);
        when(userService.syncCurrentUser(any())).thenReturn(dean);
        when(repository.saveAllAndFlush(open)).thenReturn(open);

        service.approveAllAbsences(auth);

        assertEquals(AbsenceStatus.APPROVED, first.getStatus());
        assertEquals(AbsenceStatus.APPROVED, second.getStatus());
        assertSame(dean, second.getUpdatedFrom());
        verify(mapper).toDtoList(open);
    }

    @Test
    void approveAllWithoutOpenAbsencesShouldChangeNothing() {
        when(repository.findByStatusOrderByStartDateAsc(AbsenceStatus.OPEN)).thenReturn(List.of());
        var auth = deanAuthentication();

        assertTrue(service.approveAllAbsences(auth).isEmpty());

        verify(repository, never()).saveAllAndFlush(any());
        verifyNoInteractions(userService, mapper);
    }

    private Absence existing(AbsenceStatus status) {
        return new Absence(professor, professor,
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23), "Urlaub", status);
    }

    private JwtAuthenticationToken deanAuthentication() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(dean.getId().toString())
                .build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_DEAN")));
    }
}
