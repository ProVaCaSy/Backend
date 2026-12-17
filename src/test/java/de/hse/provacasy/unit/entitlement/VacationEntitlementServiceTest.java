package de.hse.provacasy.unit.entitlement;

import java.time.Year;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.dto.VacationEntitlementRequestDTO;
import de.hse.provacasy.entitlement.VacationEntitlement;
import de.hse.provacasy.entitlement.VacationEntitlementId;
import de.hse.provacasy.entitlement.VacationEntitlementMapper;
import de.hse.provacasy.entitlement.VacationEntitlementRepository;
import de.hse.provacasy.entitlement.VacationEntitlementService;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserRepository;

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
        var request = new VacationEntitlementRequestDTO();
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
