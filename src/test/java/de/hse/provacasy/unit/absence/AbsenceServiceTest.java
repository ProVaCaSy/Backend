package de.hse.provacasy.unit.absence;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceMapper;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceService;
import de.hse.provacasy.absence.AbsenceStatus;
import de.hse.provacasy.dto.AbsenceDTO;
import de.hse.provacasy.dto.AbsenceStatusDTO;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.user.UserService;

class AbsenceServiceTest {

    private final AbsenceRepository repository =
            mock(AbsenceRepository.class);

    private final AbsenceMapper mapper =
            mock(AbsenceMapper.class);

    private final UserService userService =
            mock(UserService.class);

    private final AbsenceService service =
            new AbsenceService(repository, mapper, userService, mock(ApplicationEventPublisher.class));

    private final LocalDate from = LocalDate.of(2026, 12, 1);
    private final LocalDate to = LocalDate.of(2026, 12, 31);

    @Test
    void listsWithoutStatus() {

        Absence entity = mock(Absence.class);

        var dto = new AbsenceDTO();

        var entities = List.of(entity);

        when(repository.findInPeriod(from, to))
                .thenReturn(entities);

        when(mapper.toDtoList(entities))
                .thenReturn(List.of(dto));

        var result = service.listAbsences(from, to, null);

        assertEquals(List.of(dto), result);

        verify(repository).findInPeriod(from, to);
        verify(mapper).toDtoList(entities);
    }

    @Test
    void listsByStatus() {

        when(repository.findInPeriodWithStatus(
                from, to, AbsenceStatus.OPEN))
                .thenReturn(List.of());

        when(mapper.toDtoList(List.of()))
                .thenReturn(List.of());

        var result = service.listAbsences(
                from,
                to,
                AbsenceStatusDTO.OPEN
        );

        assertTrue(result.isEmpty());

        verify(repository).findInPeriodWithStatus(
                from, to, AbsenceStatus.OPEN);
    }

    @Test
    void rejectsInvalidRange() {

        assertThrows(
                InvalidRequestException.class,
                () -> service.listAbsences(to, from, null)
        );

        verifyNoInteractions(repository, mapper, userService);
    }

    @Test
    void rejectsMissingDates() {

        assertThrows(
                InvalidRequestException.class,
                () -> service.listAbsences(null, to, null)
        );

        assertThrows(
                InvalidRequestException.class,
                () -> service.listAbsences(from, null, null)
        );

        verifyNoInteractions(repository, mapper, userService);
    }

    @Test
    void allowsSingleDay() {

        when(repository.findInPeriod(from, from))
                .thenReturn(List.of());

        when(mapper.toDtoList(List.of()))
                .thenReturn(List.of());

        var result = service.listAbsences(from, from, null);

        assertTrue(result.isEmpty());

        verify(repository).findInPeriod(from, from);
    }
}