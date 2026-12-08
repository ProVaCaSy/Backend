package de.hs_esslingen.provacasy_backend.entitlement;

import java.time.Year;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import de.hs_esslingen.provacasy_backend.dto.VacationEntitlementRequest;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.user.User;
import de.hs_esslingen.provacasy_backend.user.UserRepository;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VacationEntitlementServiceTest {
    private final VacationEntitlementRepository repository = mock(VacationEntitlementRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final VacationEntitlementMapper mapper = mock(VacationEntitlementMapper.class);
    private final VacationEntitlementService service = new VacationEntitlementService(repository, users, mapper);
    private final User user = new User(UUID.randomUUID(), "Max", "Muster", "max@example.com");

    @Test
    void defaultsToThirtyAndUsesMostRecentPreviousEntitlement() {
        var id = new VacationEntitlementId(user.getId(), (short) 2026);
        when(repository.findById(id)).thenReturn(Optional.empty());
        when(repository.findLatestBefore(user.getId(), (short) 2026)).thenReturn(Optional.empty());
        assertEquals(30, service.getEntitlement(user.getId(), 2026));
        when(repository.findLatestBefore(user.getId(), (short) 2026)).thenReturn(Optional.of(
                new VacationEntitlement(user, (short) 2024, (short) 25)));
        assertEquals(25, service.getEntitlement(user.getId(), 2026));
        when(repository.findById(id)).thenReturn(Optional.of(new VacationEntitlement(user, (short) 2026, (short) 0)));
        assertEquals(0, service.getEntitlement(user.getId(), 2026));
    }

    @Test
    void changesOnlyCurrentYearAndRejectsInvalidDays() {
        int year = Year.now(ZoneId.of("Europe/Berlin")).getValue();
        var request = new VacationEntitlementRequest();
        var userId = user.getId();
        request.setDays(28);
        assertThrows(InvalidRequestException.class, () -> service.setEntitlement(userId, year - 1, request));
        request.setDays(-1);
        assertThrows(InvalidRequestException.class, () -> service.setEntitlement(userId, year, request));
        verifyNoInteractions(repository, users);
        request.setDays(28);
        user.setFacultyMember(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.save(any(VacationEntitlement.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service.setEntitlement(user.getId(), year, request);
        verify(repository).save(argThat(saved -> saved.getYear() == year && saved.getDays() == 28));
    }
}
