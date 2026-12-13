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

// Service für die Berechnung von Urlaubsstatistiken.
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

        // Berechtigungen prüfen: Nur Fakultätsmitglieder dürfen Statistiken einsehen.
        boolean facultyView = hasRole(authentication, "ROLE_SECRETARIAT") || hasRole(authentication, "ROLE_DEAN");
        if (!facultyView && !hasRole(authentication, "ROLE_PROFESSOR")) {
            throw new AccessDeniedException("Statistics require a faculty role.");
        }

        // Jahr validieren: Nur Jahre zwischen 2000 und 9999 sind zulässig.
        int currentYear = Year.now(ZoneId.of("Europe/Berlin")).getValue();
        int year = requestedYear == null ? currentYear : requestedYear;
        if (year < 2000 || year > 9999) {
            throw new InvalidRequestException("Year must be between 2000 and 9999.");
        }
        if (!facultyView && year != currentYear) {
            throw new AccessDeniedException("Professors may only view the current year.");
        }

        // Aktuelle Benutzeridentität synchronisieren und die Liste der relevanten Benutzer abrufen
        User caller = userService.syncCurrentUser(authentication.getToken());
        List<User> users = facultyView
                ? userRepository.findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc()
                : List.of(caller);
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);

        // Feiertage des Jahres abrufen, um Arbeitstage korrekt zu zählen
        Set<LocalDate> holidays = workingDayCalculator.holidaysForYear(year);

        // Abwesenheiten des Jahres abrufen und nach Benutzer gruppieren, nur offene und genehmigte Abwesenheiten berücksichtigen
        List<Absence> absences = facultyView
                ? absenceRepository.findInPeriod(from, to)
                : absenceRepository.findInPeriodForUser(caller.getId(), from, to);

        // Abwesenheiten nach Benutzer-ID gruppieren, um die Berechnung zu erleichtern
        Map<UUID, List<Absence>> byUser = absences.stream()
                .filter(absence -> absence.getStatus() == AbsenceStatus.OPEN
                        || absence.getStatus() == AbsenceStatus.APPROVED)
                .collect(Collectors.groupingBy(absence -> absence.getUser().getId()));

        // Für jeden Benutzer die Statistik berechnen und in der Antwort zusammenfassen
        List<VacationStatistics> statistics = users.stream()
                .map(user -> calculate(user, year, from, to, holidays,
                        byUser.getOrDefault(user.getId(), List.of())))
                .toList();
        StatisticsResponse response = new StatisticsResponse();
        response.setYear(year);
        response.setUsers(statistics);
        return response;
    }

    // Berechnet die Statistik für einen einzelnen Benutzer, einschließlich der Aufschlüsselung nach Monaten
    private VacationStatistics calculate(User user, int year, LocalDate from, LocalDate to,
            Set<LocalDate> holidays, List<Absence> absences) {
        int[] monthly = new int[12];

        // Doppelte Tage vermeiden, falls mehrere Abwesenheiten denselben Tag abdecken
        Set<LocalDate> countedDays = new HashSet<>();
        for (Absence absence : absences) {
            LocalDate start = absence.getStartDate().isBefore(from) ? from : absence.getStartDate();
            LocalDate end = absence.getEndDate().isAfter(to) ? to : absence.getEndDate();

            // Jeden Tag im Abwesenheitszeitraum prüfen und Arbeitstage zählen
            for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                if (workingDayCalculator.isWorkingDay(day, holidays) && countedDays.add(day)) {
                    monthly[day.getMonthValue() - 1]++;
                }
            }
        }

        // Monatliche Aufschlüsselung in DTOs umwandeln und Gesamtanzahl der genutzten Tage berechnen
        List<MonthlyVacationDays> breakdown = new ArrayList<>(12);
        int used = 0;
        for (int month = 1; month <= 12; month++) {
            MonthlyVacationDays entry = new MonthlyVacationDays();
            entry.setMonth(month);
            entry.setDays(monthly[month - 1]);
            breakdown.add(entry);
            used += monthly[month - 1];
        }
        // Urlaubsanspruch und verbleibende Tage abrufen
        int entitlement = entitlementService.getEntitlement(user.getId(), year);
        int remaining = entitlement - used;

        // Ergebnisobjekt erstellen und mit den berechneten Werten füllen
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

    // Prüft, ob der authentifizierte Benutzer eine bestimmte Rolle hat
    private boolean hasRole(JwtAuthenticationToken authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(role));
    }
}
