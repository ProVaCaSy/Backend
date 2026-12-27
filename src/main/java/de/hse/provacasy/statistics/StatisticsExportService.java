package de.hse.provacasy.statistics;

import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.exception.InvalidRequestException;

@Service
public class StatisticsExportService {

    private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final StatisticsService statisticsService;
    private final StatisticsCsvWriter csvWriter;
    private final StatisticsPdfWriter pdfWriter;

    public StatisticsExportService(StatisticsService statisticsService, StatisticsCsvWriter csvWriter,
            StatisticsPdfWriter pdfWriter) {
        this.statisticsService = statisticsService;
        this.csvWriter = csvWriter;
        this.pdfWriter = pdfWriter;
    }

    public StatisticsExport export(Integer year, String type, JwtAuthenticationToken authentication) {
        StatisticsResponseDTO statistics = statisticsService.getStatistics(year, authentication);
        String filename = "statistics-" + statistics.getYear() + "." + type;
        return switch (type) {
            case "csv" -> file(csvWriter.write(statistics), filename, TEXT_CSV);
            case "pdf" -> file(pdfWriter.write(statistics), filename, MediaType.APPLICATION_PDF);
            default -> throw new InvalidRequestException("Type must be csv or pdf.");
        };
    }

    private static StatisticsExport file(byte[] content, String filename, MediaType contentType) {
        return new StatisticsExport(new ByteArrayResource(content), filename, contentType);
    }
}
