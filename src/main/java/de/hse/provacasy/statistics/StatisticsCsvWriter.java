package de.hse.provacasy.statistics;

import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.dto.VacationStatisticsDTO;

@Component
public class StatisticsCsvWriter {

    // Excel erkennt UTF-8 nur mit BOM und erwartet im deutschen Gebietsschema Semikolons.
    private static final String BOM = "\uFEFF";
    private static final String SEPARATOR = ";";
    private static final String LINE_END = "\r\n";
    private static final String HEADER = "Nachname;Vorname;Anspruch;Genommen;Rest;Überplant";

    public byte[] write(StatisticsResponseDTO statistics) {
        StringBuilder csv = new StringBuilder(BOM).append(HEADER).append(LINE_END);
        for (VacationStatisticsDTO user : statistics.getUsers()) {
            String overplanned = Boolean.TRUE.equals(user.getOverplanned()) ? "ja" : "nein";
            csv.append(String.join(SEPARATOR, quote(user.getLastName()), quote(user.getFirstName()),
                    String.valueOf(user.getEntitlementDays()), String.valueOf(user.getUsedDays()),
                    String.valueOf(user.getRemainingDays()), overplanned)).append(LINE_END);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String quote(String value) {
        return value == null ? "" : "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
