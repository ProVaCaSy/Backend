package de.hse.provacasy.unit.statistics;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.dto.VacationStatisticsDTO;
import de.hse.provacasy.statistics.StatisticsCsvWriter;

class StatisticsCsvWriterTest {
    private final StatisticsCsvWriter writer = new StatisticsCsvWriter();

    private VacationStatisticsDTO user(String lastName, String firstName, int used) {
        VacationStatisticsDTO user = new VacationStatisticsDTO();
        user.setUserId(UUID.randomUUID());
        user.setLastName(lastName);
        user.setFirstName(firstName);
        user.setEntitlementDays(30);
        user.setUsedDays(used);
        user.setRemainingDays(30 - used);
        user.setOverplanned(used > 30);
        user.setDaysByMonth(List.of());
        return user;
    }

    private String write(VacationStatisticsDTO... users) {
        StatisticsResponseDTO statistics = new StatisticsResponseDTO();
        statistics.setYear(2026);
        statistics.setUsers(List.of(users));
        return new String(writer.write(statistics), StandardCharsets.UTF_8);
    }

    @Test
    void startsWithBom() {
        assertTrue(write().startsWith("\uFEFF"));
    }

    @Test
    void writesHeaderAndRow() {
        String expected = """
                \uFEFFNachname;Vorname;Anspruch;Genommen;Rest;Überplant\r
                "Müller";"Anna";30;12;18;nein\r
                """;
        assertEquals(expected, write(user("Müller", "Anna", 12)));
    }

    @Test
    void escapesQuotes() {
        assertTrue(write(user("O\"Neil", "Sam", 0)).contains("\"O\"\"Neil\""));
    }

    @Test
    void keepsSemicolonInName() {
        assertTrue(write(user("Meier;Schulz", "Eva", 0)).contains("\"Meier;Schulz\";\"Eva\""));
    }

    @Test
    void marksOverplanned() {
        assertTrue(write(user("Becker", "Jonas", 31)).endsWith(";30;31;-1;ja\r\n"));
    }

    @Test
    void nullNameStaysEmpty() {
        assertTrue(write(user(null, null, 0)).endsWith("\r\n;;30;0;30;nein\r\n"));
    }
}
