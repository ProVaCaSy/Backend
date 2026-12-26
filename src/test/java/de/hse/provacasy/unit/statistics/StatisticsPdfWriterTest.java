package de.hse.provacasy.unit.statistics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.dto.VacationStatisticsDTO;
import de.hse.provacasy.statistics.StatisticsPdfWriter;

class StatisticsPdfWriterTest {
    private final StatisticsPdfWriter writer = new StatisticsPdfWriter();

    private VacationStatisticsDTO user(String lastName) {
        return user(lastName, 12);
    }

    private VacationStatisticsDTO user(String lastName, int used) {
        VacationStatisticsDTO user = new VacationStatisticsDTO();
        user.setUserId(UUID.randomUUID());
        user.setLastName(lastName);
        user.setFirstName("Anna");
        user.setEntitlementDays(30);
        user.setUsedDays(used);
        user.setRemainingDays(30 - used);
        user.setOverplanned(used > 30);
        user.setDaysByMonth(List.of());
        return user;
    }

    private String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private byte[] write(List<VacationStatisticsDTO> users) {
        StatisticsResponseDTO statistics = new StatisticsResponseDTO();
        statistics.setYear(2026);
        statistics.setUsers(users);
        return writer.write(statistics);
    }

    private List<VacationStatisticsDTO> users(int count) {
        return IntStream.range(0, count).mapToObj(i -> user("Name" + i)).toList();
    }

    @Test
    void writesPdfHeader() {
        assertEquals("%PDF-", new String(write(List.of()), 0, 5, StandardCharsets.US_ASCII));
    }

    @Test
    void containsTitleAndName() throws IOException {
        String text = text(write(List.of(user("Müller"))));
        assertTrue(text.contains("Urlaubsstatistik 2026"));
        assertTrue(text.contains("Müller"));
        assertTrue(text.contains("Überplant"));
    }

    @Test
    void marksOverplanned() throws IOException {
        assertTrue(text(write(List.of(user("Becker", 31)))).contains("-1 ja"));
    }

    @Test
    void nullNameWritesPdf() throws IOException {
        assertTrue(text(write(List.of(user(null)))).contains("Anna"));
    }

    @Test
    void emptyHasOnePage() throws IOException {
        try (PDDocument document = Loader.loadPDF(write(List.of()))) {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    void fullPageStaysOnePage() throws IOException {
        try (PDDocument document = Loader.loadPDF(write(users(StatisticsPdfWriter.ROWS_PER_PAGE)))) {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    void breaksPages() throws IOException {
        try (PDDocument document = Loader.loadPDF(write(users(StatisticsPdfWriter.ROWS_PER_PAGE + 1)))) {
            assertEquals(2, document.getNumberOfPages());
        }
    }
}
