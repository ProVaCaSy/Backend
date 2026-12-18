package de.hse.provacasy.unit.holiday;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import de.hse.provacasy.holiday.PublicHoliday;
import de.hse.provacasy.holiday.PublicHolidayMapper;

// Reiner Unit Test: kein Spring, keine Datenbank, läuft deshalb in Sekundenbruchteilen.
// Jeder Test hat drei Teile: vorbereiten (Entity bauen), ausführen (mappen), prüfen (assert).
class PublicHolidayMapperTest {

    private final PublicHolidayMapper mapper = Mappers.getMapper(PublicHolidayMapper.class);

    @Test
    void dateAndNameShouldBeCopied() {
        PublicHoliday holiday = new PublicHoliday(LocalDate.of(2026, 12, 25), "1. Weihnachtstag");

        var dto = mapper.toDto(holiday);

        assertEquals(LocalDate.of(2026, 12, 25), dto.getDate());
        assertEquals("1. Weihnachtstag", dto.getName());
    }

    @Test
    void everyHolidayInListShouldBeMapped() {
        List<PublicHoliday> holidays = List.of(
                new PublicHoliday(LocalDate.of(2026, 12, 24), "Heiligabend"),
                new PublicHoliday(LocalDate.of(2026, 12, 31), "Silvester"));

        var dtos = mapper.toDtoList(holidays);

        assertEquals(2, dtos.size());
        assertEquals(LocalDate.of(2026, 12, 24), dtos.get(0).getDate());
        assertEquals("Silvester", dtos.get(1).getName());
    }

    @Test
    void nullShouldStayNull() {
        assertNull(mapper.toDto(null));
    }
}
