package de.hse.provacasy.statistics;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.dto.VacationStatisticsDTO;

@Component
public class StatisticsPdfWriter {

    public static final int ROWS_PER_PAGE = 30;
    private static final float MARGIN = 50;
    private static final float ROW_HEIGHT = 18;
    private static final float[] COLUMNS = {0, 130, 250, 320, 395, 445};
    private static final String[] HEADERS = {"Nachname", "Vorname", "Anspruch", "Genommen", "Rest", "Überplant"};
    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    public byte[] write(StatisticsResponseDTO statistics) {
        List<VacationStatisticsDTO> users = statistics.getUsers();
        int pages = Math.max(1, (users.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int page = 0; page < pages; page++) {
                int from = page * ROWS_PER_PAGE;
                int to = Math.min(from + ROWS_PER_PAGE, users.size());
                writePage(document, statistics.getYear(), users.subList(from, to));
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Statistics PDF could not be created.", e);
        }
    }

    private void writePage(PDDocument document, int year, List<VacationStatisticsDTO> users) throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            float y = page.getMediaBox().getHeight() - MARGIN;
            text(content, BOLD, 14, MARGIN, y, "Urlaubsstatistik " + year);
            y -= 2 * ROW_HEIGHT;
            writeRow(content, BOLD, y, HEADERS);
            for (VacationStatisticsDTO user : users) {
                y -= ROW_HEIGHT;
                boolean overplanned = Boolean.TRUE.equals(user.getOverplanned());
                content.setNonStrokingColor(overplanned ? Color.RED : Color.BLACK);
                writeRow(content, REGULAR, y, user.getLastName(), user.getFirstName(),
                        String.valueOf(user.getEntitlementDays()), String.valueOf(user.getUsedDays()),
                        String.valueOf(user.getRemainingDays()), overplanned ? "ja" : "nein");
            }
        }
    }

    private void writeRow(PDPageContentStream content, PDType1Font font, float y, String... cells) throws IOException {
        for (int column = 0; column < cells.length; column++) {
            text(content, font, 10, MARGIN + COLUMNS[column], y, cells[column]);
        }
    }

    private void text(PDPageContentStream content, PDType1Font font, float size, float x, float y, String value)
            throws IOException {
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(value == null ? "" : value);
        content.endText();
    }
}
