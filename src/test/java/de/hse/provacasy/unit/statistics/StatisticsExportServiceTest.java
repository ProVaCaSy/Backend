package de.hse.provacasy.unit.statistics;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.statistics.StatisticsCsvWriter;
import de.hse.provacasy.statistics.StatisticsExport;
import de.hse.provacasy.statistics.StatisticsExportService;
import de.hse.provacasy.statistics.StatisticsPdfWriter;
import de.hse.provacasy.statistics.StatisticsService;

class StatisticsExportServiceTest {
    private final StatisticsService statisticsService = mock(StatisticsService.class);
    private final StatisticsCsvWriter csvWriter = mock(StatisticsCsvWriter.class);
    private final StatisticsPdfWriter pdfWriter = mock(StatisticsPdfWriter.class);
    private final StatisticsExportService service = new StatisticsExportService(statisticsService, csvWriter,
            pdfWriter);
    private final JwtAuthenticationToken auth = mock(JwtAuthenticationToken.class);

    private StatisticsResponseDTO statistics(Integer requestedYear, int year) {
        StatisticsResponseDTO statistics = new StatisticsResponseDTO();
        statistics.setYear(year);
        statistics.setUsers(List.of());
        when(statisticsService.getStatistics(requestedYear, auth)).thenReturn(statistics);
        return statistics;
    }

    @Test
    void exportsCsv() throws IOException {
        StatisticsResponseDTO statistics = statistics(2026, 2026);
        when(csvWriter.write(statistics)).thenReturn(new byte[] {1, 2});
        StatisticsExport export = service.export(2026, "csv", auth);
        assertEquals("statistics-2026.csv", export.filename());
        assertEquals(MediaType.parseMediaType("text/csv;charset=UTF-8"), export.contentType());
        assertArrayEquals(new byte[] {1, 2}, export.content().getContentAsByteArray());
        verifyNoInteractions(pdfWriter);
    }

    @Test
    void exportsPdf() throws IOException {
        StatisticsResponseDTO statistics = statistics(2026, 2026);
        when(pdfWriter.write(statistics)).thenReturn(new byte[] {3});
        StatisticsExport export = service.export(2026, "pdf", auth);
        assertEquals("statistics-2026.pdf", export.filename());
        assertEquals(MediaType.APPLICATION_PDF, export.contentType());
        assertArrayEquals(new byte[] {3}, export.content().getContentAsByteArray());
        verifyNoInteractions(csvWriter);
    }

    @Test
    void namesFileByResolvedYear() {
        StatisticsResponseDTO statistics = statistics(null, 2027);
        when(csvWriter.write(statistics)).thenReturn(new byte[0]);
        assertEquals("statistics-2027.csv", service.export(null, "csv", auth).filename());
    }

    @Test
    void rejectsUnknownType() {
        statistics(2026, 2026);
        assertThrows(InvalidRequestException.class, () -> service.export(2026, "xlsx", auth));
        verifyNoInteractions(csvWriter, pdfWriter);
    }
}
