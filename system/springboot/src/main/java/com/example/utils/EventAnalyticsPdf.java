package com.example.utils;

import com.example.exception.CustomException;
import com.example.service.EventAnalyticsService.ExportData;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class EventAnalyticsPdf {

    private static final int WIDTH = 842;
    private static final int HEIGHT = 595;
    private static final int SCALE = 2;
    private static final int MARGIN = 30;
    private static final int BOTTOM = HEIGHT - 38;
    private static final int LINE_HEIGHT = 14;
    private static final int[] COLUMN_WIDTHS = {32, 210, 140, 74, 110, 70, 146};
    private static final String[] HEADERS = {
            "ID", "Event / venue", "Start / end (MYT)", "Status",
            "Registered / capacity", "Committee", "Tasks (done / total)"
    };
    private static final Color PRIMARY = new Color(68, 35, 112);
    private static final Color TEXT = new Color(38, 42, 52);
    private static final Color BORDER = new Color(220, 220, 230);
    private static final Color STRIPE = new Color(247, 245, 251);

    private EventAnalyticsPdf() {}

    public static byte[] create(ExportData data, boolean admin, String keyword, String status,
                                String fromDate, String toDate) throws IOException {
        String generated = LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"))
                .format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("LRT Community Hub - Event analytics");
            ReportPage page = new ReportPage(1, generated);
            try {
                page.summary(data.summary(), admin, keyword, status, fromDate, toDate);
                page.tableHeader();
                int rowNumber = 0;
                for (Map<String, Object> row : data.rows()) {
                    List<List<TextLine>> cells = page.eventCells(row);
                    int height = page.rowHeight(cells);
                    if (page.y + height > BOTTOM) {
                        page.write(document);
                        page.close();
                        page = new ReportPage(page.number + 1, generated);
                        page.tableHeader();
                    }
                    if (page.y + height > BOTTOM) {
                        throw new CustomException("400", "Event text is too long for PDF export");
                    }
                    page.tableRow(cells, height, rowNumber++);
                }
                if (data.rows().isEmpty()) {
                    page.paragraph("No matching events.", 11, Font.PLAIN);
                }
                page.write(document);
                document.save(output);
                return output.toByteArray();
            } finally {
                page.close();
            }
        }
    }

    private static String value(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "" : clean(String.valueOf(value));
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ").strip();
    }

    private static String filterValue(String value) {
        String text = clean(value);
        return text.isEmpty() ? "All" : text;
    }

    private record TextLine(String text, Font font) {}

    // Java2D uses the local Unicode fonts and keeps multilingual reports readable.
    private static final class ReportPage implements AutoCloseable {
        private final int number;
        private final BufferedImage image;
        private final Graphics2D graphics;
        private int y = MARGIN;

        private ReportPage(int number, String generated) {
            this.number = number;
            image = new BufferedImage(WIDTH * SCALE, HEIGHT * SCALE, BufferedImage.TYPE_INT_RGB);
            graphics = image.createGraphics();
            graphics.scale(SCALE, SCALE);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, WIDTH, HEIGHT);

            paragraph("LRT Community Hub | Event analytics", 20, Font.BOLD);
            paragraph("Generated: " + generated + " MYT", 10, Font.PLAIN);
            y += 6;
        }

        private void summary(Map<String, Object> s, boolean admin, String keyword, String status,
                             String fromDate, String toDate) {
            paragraph("Scope: " + (admin ? "Administrator - all events"
                    : "Staff - assigned events and own committee/task assignments"), 11, Font.BOLD);
            paragraph("Filters: keyword = " + filterValue(keyword) + " | Status = " + filterValue(status)
                    + " | Start date = " + filterValue(fromDate) + " to " + filterValue(toDate), 10, Font.PLAIN);
            y += 6;
            paragraph("Events: " + value(s, "totalEvents") + " | Published: " + value(s, "publishedEvents")
                    + " | Draft: " + value(s, "draftEvents") + " | Cancelled: " + value(s, "cancelledEvents"),
                    11, Font.BOLD);
            paragraph("Registered / capacity: " + value(s, "registeredCount") + " / " + value(s, "capacity")
                    + " | Cancelled registrations: " + value(s, "cancelledCount")
                    + " | Actual attendance: " + value(s, "checkedInCount")
                    + " | Committee assignments: " + value(s, "committeeCount"), 11, Font.PLAIN);
            paragraph("Tasks completed / total: " + value(s, "completedCount") + " / " + value(s, "taskCount")
                    + " | Pending: " + value(s, "pendingCount") + " | In progress: " + value(s, "inProgressCount"),
                    11, Font.PLAIN);
            paragraph("Registration records are not attendance. Cancelled events retain records by registration status.",
                    10, Font.PLAIN);
            y += 8;
        }

        private void paragraph(String text, int size, int style) {
            for (TextLine line : wrap(text, WIDTH - MARGIN * 2, size, style)) {
                drawLine(line, MARGIN, y, style == Font.BOLD ? PRIMARY : TEXT);
                y += size + 5;
            }
        }

        private List<List<TextLine>> eventCells(Map<String, Object> row) {
            List<String> values = List.of(
                    value(row, "id"),
                    value(row, "title") + "\nVenue: " + value(row, "venue"),
                    value(row, "startTime") + "\n" + value(row, "endTime"),
                    value(row, "status"),
                    value(row, "registeredCount") + " / " + value(row, "capacity")
                            + "\nCancelled: " + value(row, "cancelledCount")
                            + "\nAttended: " + value(row, "checkedInCount"),
                    value(row, "committeeCount"),
                    value(row, "completedCount") + " / " + value(row, "taskCount")
                            + "\nPending: " + value(row, "pendingCount")
                            + "\nIn progress: " + value(row, "inProgressCount")
            );
            List<List<TextLine>> cells = new ArrayList<>();
            for (int i = 0; i < values.size(); i++) {
                cells.add(wrap(values.get(i), COLUMN_WIDTHS[i] - 12, 10, Font.PLAIN));
            }
            return cells;
        }

        private void tableHeader() {
            List<List<TextLine>> cells = new ArrayList<>();
            for (int i = 0; i < HEADERS.length; i++) {
                cells.add(wrap(HEADERS[i], COLUMN_WIDTHS[i] - 12, 10, Font.BOLD));
            }
            int height = rowHeight(cells);
            drawCells(cells, height, PRIMARY, Color.WHITE);
        }

        private int rowHeight(List<List<TextLine>> cells) {
            return cells.stream().mapToInt(List::size).max().orElse(1) * LINE_HEIGHT + 12;
        }

        private void tableRow(List<List<TextLine>> cells, int height, int rowNumber) {
            drawCells(cells, height, rowNumber % 2 == 0 ? Color.WHITE : STRIPE, TEXT);
        }

        private void drawCells(List<List<TextLine>> cells, int height, Color background, Color foreground) {
            int x = MARGIN;
            for (int i = 0; i < cells.size(); i++) {
                int width = COLUMN_WIDTHS[i];
                graphics.setColor(background);
                graphics.fillRect(x, y, width, height);
                graphics.setColor(BORDER);
                graphics.drawRect(x, y, width, height);
                int top = y + 6;
                for (TextLine line : cells.get(i)) {
                    drawLine(line, x + 6, top, foreground);
                    top += LINE_HEIGHT;
                }
                x += width;
            }
            y += height;
        }

        private void drawLine(TextLine line, int x, int top, Color color) {
            graphics.setFont(line.font());
            graphics.setColor(color);
            graphics.drawString(line.text(), x, top + graphics.getFontMetrics().getAscent());
        }

        private List<TextLine> wrap(String text, int width, int size, int style) {
            List<TextLine> lines = new ArrayList<>();
            for (String part : text.split("\n", -1)) {
                Font font = displayFont(part, size, style);
                FontMetrics metrics = graphics.getFontMetrics(font);
                if (part.isEmpty()) {
                    lines.add(new TextLine("", font));
                    continue;
                }

                int start = 0;
                while (start < part.length()) {
                    int end = start;
                    int lastSpace = -1;
                    while (end < part.length()) {
                        int next = end + Character.charCount(part.codePointAt(end));
                        if (end > start && metrics.stringWidth(part.substring(start, next)) > width) {
                            break;
                        }
                        if (Character.isWhitespace(part.codePointAt(end))) {
                            lastSpace = end;
                        }
                        end = next;
                    }
                    if (end < part.length() && lastSpace > start) {
                        end = lastSpace;
                    }
                    lines.add(new TextLine(part.substring(start, end).strip(), font));
                    start = end;
                    while (start < part.length() && Character.isWhitespace(part.codePointAt(start))) {
                        start += Character.charCount(part.codePointAt(start));
                    }
                }
            }
            return lines;
        }

        private Font displayFont(String text, int size, int style) {
            Font logical = new Font(Font.SANS_SERIF, style, size);
            if (logical.canDisplayUpTo(text) == -1) {
                return logical;
            }
            for (Font font : GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts()) {
                Font candidate = font.deriveFont(style, (float) size);
                if (candidate.canDisplayUpTo(text) == -1) {
                    return candidate;
                }
            }
            throw new CustomException("400", "PDF font cannot display all report text. Use CSV or install a Unicode font.");
        }

        private void write(PDDocument document) throws IOException {
            drawLine(new TextLine("Page " + number, new Font(Font.SANS_SERIF, Font.PLAIN, 10)),
                    MARGIN, HEIGHT - 25, TEXT);
            PDPage page = new PDPage(new PDRectangle(WIDTH, HEIGHT));
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.drawImage(LosslessFactory.createFromImage(document, image), 0, 0, WIDTH, HEIGHT);
            }
        }

        @Override
        public void close() {
            graphics.dispose();
            image.flush();
        }
    }
}
