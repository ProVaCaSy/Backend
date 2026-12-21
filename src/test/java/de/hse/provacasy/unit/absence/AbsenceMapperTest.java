package de.hse.provacasy.unit.absence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceMapper;
import de.hse.provacasy.absence.AbsenceStatus;
import de.hse.provacasy.dto.AbsenceStatusDTO;
import de.hse.provacasy.user.User;

class AbsenceMapperTest {

    private final AbsenceMapper mapper = Mappers.getMapper(AbsenceMapper.class);

    private final User prof = new User(UUID.randomUUID(), "Max", "Mustermann", "max@example.com");
    private final User secretary = new User(UUID.randomUUID(), "Erika", "Musterfrau", "erika@example.com");

    @Test
    void mapsAllFields() {
        Absence absence = new Absence(prof, secretary,
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23), "Urlaub", AbsenceStatus.APPROVED);
        // id, version und createdAt haben keinen Setter, im Test setzt sie ReflectionTestUtils.
        ReflectionTestUtils.setField(absence, "id", 42L);
        ReflectionTestUtils.setField(absence, "version", (short) 0);
        ReflectionTestUtils.setField(absence, "createdAt", Instant.parse("2026-11-27T10:15:30Z"));

        var dto = mapper.toDto(absence);

        assertEquals(42L, dto.getId());
        assertEquals(prof.getId(), dto.getUserId());
        assertEquals("Max", dto.getUserFirstName());
        assertEquals("Mustermann", dto.getUserLastName());
        assertEquals(secretary.getId(), dto.getCreatedFrom());
        assertNull(dto.getUpdatedFrom());
        assertEquals(LocalDate.of(2026, 12, 21), dto.getStartDate());
        assertEquals(LocalDate.of(2026, 12, 23), dto.getEndDate());
        assertEquals("Urlaub", dto.getTitle());
        assertEquals(AbsenceStatusDTO.APPROVED, dto.getStatus());
        assertEquals(0, dto.getVersion());
        assertEquals(OffsetDateTime.parse("2026-11-27T10:15:30Z"), dto.getCreatedAt());
        assertNull(dto.getUpdatedAt());
    }

    @Test
    void mapsUpdate() {
        Absence absence = new Absence(prof, prof,
                LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23), null, AbsenceStatus.OPEN);
        absence.markUpdated(secretary);

        var dto = mapper.toDto(absence);

        assertEquals(secretary.getId(), dto.getUpdatedFrom());
        assertEquals(ZoneOffset.UTC, dto.getUpdatedAt().getOffset());
    }

    @Test
    void mapsNull() {
        assertNull(mapper.toDto(null));
    }
}
