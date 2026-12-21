package com.example.service;

import com.example.service.EventAnalyticsService.ExportData;
import com.example.utils.EventAnalyticsPdf;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Service
public class EventAnalyticsExportService {

    public static final int CSV_LIMIT = 5000;
    public static final int PDF_LIMIT = 500;

    private static final List<String> HEADERS = List.of(
            "Event ID", "Title", "Location", "Status", "Start time (MYT)", "End time (MYT)",
            "Capacity", "Registered", "Cancelled registrations", "Actual attendance", "Committee assignments",
            "Total tasks", "Pending tasks", "In progress tasks", "Completed tasks");
    private static final List<String> FIELDS = List.of(
            "id", "title", "venue", "status", "startTime", "endTime",
            "capacity", "registeredCount", "cancelledCount", "checkedInCount", "committeeCount",
            "taskCount", "pendingCount", "inProgressCount", "completedCount");

    public byte[] csv(ExportData data) {
        // UTF-8 BOM preserves multilingual text when opened in Excel.
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendRow(csv, HEADERS);
        for (Map<String, Object> row : data.rows()) {
            appendRow(csv, FIELDS.stream().map(row::get).toList());
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] pdf(ExportData data, boolean admin, String keyword, String status,
                      String fromDate, String toDate) throws IOException {
        return EventAnalyticsPdf.create(data, admin, keyword, status, fromDate, toDate);
    }

    private void appendRow(StringBuilder csv, List<?> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            Object value = values.get(i);
            String text = value == null ? "" : String.valueOf(value);
            if (value instanceof String && formulaRisk(text)) {
                text = "'" + text;
            }
            csv.append('"').append(text.replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    private boolean formulaRisk(String text) {
        // Quoting alone does not stop spreadsheet formulas.
        for (int i = 0; i < text.length();) {
            int ch = text.codePointAt(i);
            if (ch == '\t' || ch == '\r' || ch == '\n') {
                return true;
            }
            if (Character.isWhitespace(ch) || Character.isSpaceChar(ch)
                    || Character.isISOControl(ch) || Character.getType(ch) == Character.FORMAT) {
                i += Character.charCount(ch);
                continue;
            }
            return ch == '=' || ch == '+' || ch == '-' || ch == '@'
                    || ch == '＝' || ch == '＋' || ch == '－' || ch == '＠';
        }
        return false;
    }
}
