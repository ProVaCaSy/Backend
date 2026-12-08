package de.hs_esslingen.provacasy_backend.statistics;

import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import de.hs_esslingen.provacasy_backend.absence.Absence;
import de.hs_esslingen.provacasy_backend.absence.AbsenceRepository;
import de.hs_esslingen.provacasy_backend.absence.AbsenceStatus;
import de.hs_esslingen.provacasy_backend.entitlement.VacationEntitlementService;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.holiday.WorkingDayCalculator;
import de.hs_esslingen.provacasy_backend.holiday.PublicHolidayService;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserRepository;
import de.hs_esslingen.provacasy_backend.user.UserService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StatisticsServiceTest {
    private final AbsenceRepository absences = mock(AbsenceRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final VacationEntitlementService entitlement = mock(VacationEntitlementService.class);
    private final PublicHolidayService holidays = mock(PublicHolidayService.class);
    private final StatisticsService service = new StatisticsService(absences, users, userService,
            entitlement, new WorkingDayCalculator(holidays));
    private final User caller = new User(UUID.randomUUID(), "Max", "Muster", "max@example.com");
    private final User other = new User(UUID.randomUUID(), "Anna", "Muster", "anna@example.com");
    private final int currentYear = Year.now(ZoneId.of("Europe/Berlin")).getValue();
    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 12, 31);

    private JwtAuthenticationToken auth(String role) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(caller.getId().toString()).build();
        when(userService.syncCurrentUser(jwt)).thenReturn(caller);
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private Absence absence(User user, String start, String end, AbsenceStatus status) {
        return new Absence(user, user, LocalDate.parse(start), LocalDate.parse(end), null, status);
    }

    @Test
    void facultyStatisticsSplitMonthsAndYearsAndIgnoreRejectedDays() {
        when(holidays.getHolidays(2026)).thenReturn(List.of(
                new PublicHolidayService.Holiday(LocalDate.of(2026, 1, 1), "Neujahr"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 1, 6), "Heilige Drei Könige"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 5, 1), "Tag der Arbeit"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 24), "Heiligabend"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 25), "Weihnachten"),
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 31), "Silvester")));
        when(users.findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc()).thenReturn(List.of(caller, other));
        when(absences.findInPeriod(from, to)).thenReturn(List.of(
                absence(caller, "2025-12-29", "2026-01-07", AbsenceStatus.OPEN),
                absence(caller, "2026-04-30", "2026-05-04", AbsenceStatus.APPROVED),
                absence(caller, "2026-12-23", "2027-01-04", AbsenceStatus.APPROVED),
                absence(caller, "2026-06-01", "2026-06-05", AbsenceStatus.REJECTED)));
        when(entitlement.getEntitlement(caller.getId(), 2026)).thenReturn(5);
        when(entitlement.getEntitlement(other.getId(), 2026)).thenReturn(30);
        var response = service.getStatistics(2026, auth("DEAN"));
        assertEquals(2, response.getUsers().size());
        verify(holidays, times(1)).getHolidays(2026);
        var row = response.getUsers().get(0);
        assertEquals(3, row.getDaysByMonth().get(0).getDays());
        assertEquals(1, row.getDaysByMonth().get(3).getDays());
        assertEquals(1, row.getDaysByMonth().get(4).getDays());
        assertEquals(4, row.getDaysByMonth().get(11).getDays());
        assertEquals(9, row.getUsedDays());
        assertEquals(-4, row.getRemainingDays());
        assertTrue(row.getOverplanned());
        assertEquals(12, row.getDaysByMonth().size());
        assertEquals(0, response.getUsers().get(1).getUsedDays());
        assertEquals(30, response.getUsers().get(1).getRemainingDays());
    }

    @Test
    void professorCanOnlyReadOwnCurrentYear() {
        var authentication = auth("PROFESSOR");
        when(holidays.getHolidays(currentYear)).thenReturn(List.of());
        var start = LocalDate.of(currentYear, 1, 1);
        var end = LocalDate.of(currentYear, 12, 31);
        when(absences.findInPeriodForUser(caller.getId(), start, end)).thenReturn(List.of());
        when(entitlement.getEntitlement(caller.getId(), currentYear)).thenReturn(30);
        var response = service.getStatistics(null, authentication);
        assertEquals(currentYear, response.getYear());
        assertEquals(1, response.getUsers().size());
        assertEquals(caller.getId(), response.getUsers().getFirst().getUserId());
        assertThrows(AccessDeniedException.class, () -> service.getStatistics(currentYear - 1, authentication));
        verifyNoInteractions(users);
        verify(absences, never()).findInPeriod(any(), any());
    }

    @Test
    void rejectsUnknownRoleAndInvalidYear() {
        var student = auth("STUDENT");
        var dean = auth("DEAN");
        assertThrows(AccessDeniedException.class, () -> service.getStatistics(null, student));
        assertThrows(InvalidRequestException.class, () -> service.getStatistics(10000, dean));
        verifyNoInteractions(absences, users, entitlement);
    }
}
