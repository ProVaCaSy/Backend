package de.hs_esslingen.provacasy_backend.statistics;

import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.hs_esslingen.provacasy_backend.absence.Absence;
import de.hs_esslingen.provacasy_backend.absence.AbsenceRepository;
import de.hs_esslingen.provacasy_backend.absence.AbsenceStatus;
import de.hs_esslingen.provacasy_backend.dto.MonthlyVacationDays;
import de.hs_esslingen.provacasy_backend.dto.StatisticsResponse;
import de.hs_esslingen.provacasy_backend.dto.VacationStatistics;
import de.hs_esslingen.provacasy_backend.entitlement.VacationEntitlementService;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.holiday.WorkingDayCalculator;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserRepository;
import de.hs_esslingen.provacasy_backend.user.UserService;

@Service
public class StatisticsService {

    private final AbsenceRepository absenceRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final VacationEntitlementService entitlementService;
    private final WorkingDayCalculator workingDayCalculator;

    public StatisticsService(AbsenceRepository absenceRepository, UserRepository userRepository,
            UserService userService, VacationEntitlementService entitlementService,
            WorkingDayCalculator workingDayCalculator) {
        this.absenceRepository = absenceRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.entitlementService = entitlementService;
        this.workingDayCalculator = workingDayCalculator;
    }

    @Transactional
    public StatisticsResponse getStatistics(Integer requestedYear, JwtAuthenticationToken authentication) {
        boolean facultyView = hasRole(authentication, "ROLE_SECRETARIAT") || hasRole(authentication, "ROLE_DEAN");
        if (!facultyView && !hasRole(authentication, "ROLE_PROFESSOR")) {
            throw new AccessDeniedException("Statistics require a faculty role.");
        }
        int currentYear = Year.now(ZoneId.of("Europe/Berlin")).getValue();
        int year = requestedYear == null ? currentYear : requestedYear;
        if (year < 2000 || year > 9999) {
            throw new InvalidRequestException("Year must be between 2000 and 9999.");
        }
        if (!facultyView && year != currentYear) {
            throw new AccessDeniedException("Professors may only view the current year.");
        }

        // Synchronize the caller just as /users/me does.
        User caller = userService.syncCurrentUser(authentication.getToken());
        List<User> users = facultyView
                ? userRepository.findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc()
                : List.of(caller);
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        // Fetch once for the requested year, then reuse the same holiday set for every person.
        Set<LocalDate> holidays = workingDayCalculator.holidaysForYear(year);

        List<Absence> absences = facultyView
                ? absenceRepository.findInPeriod(from, to)
                : absenceRepository.findInPeriodForUser(caller.getId(), from, to);
        Map<UUID, List<Absence>> byUser = absences.stream()
                .filter(absence -> absence.getStatus() == AbsenceStatus.OPEN
                        || absence.getStatus() == AbsenceStatus.APPROVED)
                .collect(Collectors.groupingBy(absence -> absence.getUser().getId()));

        List<VacationStatistics> statistics = users.stream()
                .map(user -> calculate(user, year, from, to, holidays,
                        byUser.getOrDefault(user.getId(), List.of())))
                .toList();
        StatisticsResponse response = new StatisticsResponse();
        response.setYear(year);
        response.setUsers(statistics);
        return response;
    }

    private VacationStatistics calculate(User user, int year, LocalDate from, LocalDate to,
            Set<LocalDate> holidays, List<Absence> absences) {
        int[] monthly = new int[12];
        Set<LocalDate> countedDays = new HashSet<>();
        for (Absence absence : absences) {
            LocalDate start = absence.getStartDate().isBefore(from) ? from : absence.getStartDate();
            LocalDate end = absence.getEndDate().isAfter(to) ? to : absence.getEndDate();
            for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                if (workingDayCalculator.isWorkingDay(day, holidays) && countedDays.add(day)) {
                    monthly[day.getMonthValue() - 1]++;
                }
            }
        }

        List<MonthlyVacationDays> breakdown = new ArrayList<>(12);
        int used = 0;
        for (int month = 1; month <= 12; month++) {
            MonthlyVacationDays entry = new MonthlyVacationDays();
            entry.setMonth(month);
            entry.setDays(monthly[month - 1]);
            breakdown.add(entry);
            used += monthly[month - 1];
        }
        int entitlement = entitlementService.getEntitlement(user.getId(), year);
        int remaining = entitlement - used;

        VacationStatistics result = new VacationStatistics();
        result.setUserId(user.getId());
        result.setFirstName(user.getFirstName());
        result.setLastName(user.getLastName());
        result.setEntitlementDays(entitlement);
        result.setUsedDays(used);
        result.setRemainingDays(remaining);
        result.setOverplanned(remaining < 0);
        result.setDaysByMonth(breakdown);
        return result;
    }

    private boolean hasRole(JwtAuthenticationToken authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(role));
    }
}
