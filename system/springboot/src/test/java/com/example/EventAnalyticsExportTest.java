package com.example;

import com.example.controller.EventAnalyticsExportController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventAnalyticsMapper;
import com.example.mapper.EventAttendanceMapper;
import com.example.mapper.EventLogisticsMapper;
import com.example.service.EventAnalyticsExportService;
import com.example.service.EventAnalyticsService;
import com.example.service.EventAnalyticsService.ExportData;
import com.example.service.Phase5Service;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EventAnalyticsExportTest {

    private EventAnalyticsMapper mapper;
    private EventAnalyticsService analytics;
    private EventAnalyticsExportService exports;
    private Phase5Service phase5;
    private EventAnalyticsExportController controller;

    @BeforeEach
    void setUp() {
        mapper = mock(EventAnalyticsMapper.class);
        CommunityEventMapper events = mock(CommunityEventMapper.class);
        EventLogisticsMapper logistics = mock(EventLogisticsMapper.class);
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(logistics.schemaColumnCount()).thenReturn(14);

        analytics = new EventAnalyticsService();
        ReflectionTestUtils.setField(analytics, "mapper", mapper);
        ReflectionTestUtils.setField(analytics, "eventMapper", events);
        ReflectionTestUtils.setField(analytics, "logisticsMapper", logistics);
        EventAttendanceMapper attendance = mock(EventAttendanceMapper.class);
        when(attendance.schemaColumns()).thenReturn(6);
        ReflectionTestUtils.setField(analytics, "attendanceMapper", attendance);
        exports = new EventAnalyticsExportService();
        phase5 = mock(Phase5Service.class);
        controller = new EventAnalyticsExportController();
        ReflectionTestUtils.setField(controller, "analytics", analytics);
        ReflectionTestUtils.setField(controller, "exports", exports);
        ReflectionTestUtils.setField(controller, "phase5", phase5);
    }

    private Map<String, Object> counts() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("capacity", 5L);
        row.put("registeredCount", 2L);
        row.put("cancelledCount", 1L);
        row.put("checkedInCount", 1L);
        row.put("committeeCount", 1L);
        row.put("taskCount", 3L);
        row.put("pendingCount", 1L);
        row.put("inProgressCount", 1L);
        row.put("completedCount", 1L);
        return row;
    }

    private Map<String, Object> summary(int total) {
        Map<String, Object> data = counts();
        data.replaceAll((key, value) -> ((Number) value).longValue() * total);
        data.put("totalEvents", (long) total);
        data.put("draftEvents", 0L);
        data.put("publishedEvents", (long) total);
        data.put("cancelledEvents", 0L);
        return data;
    }

    private Map<String, Object> event(int id, String title, String venue) {
        Map<String, Object> row = counts();
        row.put("id", id);
        row.put("title", title);
        row.put("venue", venue);
        row.put("status", "PUBLISHED");
        row.put("startTime", "2027-01-01 10:00:00");
        row.put("endTime", "2027-01-01 12:00:00");
        return row;
    }

    private MockHttpServletRequest request(String role, int id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", role);
        request.setAttribute("authenticatedId", id);
        return request;
    }

    @Test
    void exportUsesAllFilteredRowsAndStaffScope() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 1; i <= 55; i++) {
            rows.add(event(i, "Community meeting", "Hall"));
        }
        when(mapper.summary(anyMap())).thenReturn(summary(55));
        when(mapper.list(anyMap())).thenReturn(rows);

        ExportData result = analytics.exportData(false, 7, " Hall ", "PUBLISHED",
                "2027-01-01", "2027-01-31", 5000);

        assertEquals(55, result.rows().size());
        assertEquals(55L, result.summary().get("totalEvents"));
        verify(mapper).summary(argThat(filters -> Boolean.FALSE.equals(filters.get("admin"))
                && Integer.valueOf(7).equals(filters.get("viewerId"))
                && "Hall".equals(filters.get("keyword"))
                && "PUBLISHED".equals(filters.get("status"))
                && "2027-01-01 00:00:00".equals(filters.get("fromTime"))
                && "2027-01-31 23:59:59".equals(filters.get("toTime"))));
        verify(mapper).list(argThat(filters -> Integer.valueOf(55).equals(filters.get("limit"))
                && Long.valueOf(0).equals(filters.get("offset"))));
    }

    @Test
    void tooManyRowsAndIncompleteResultsAreNotSilentlyTruncated() {
        when(mapper.summary(anyMap())).thenReturn(summary(501));
        assertEquals("400", assertThrows(CustomException.class, () -> analytics.exportData(
                true, 2, "", "", "", "", 500)).getCode());
        verify(mapper, never()).list(anyMap());

        when(mapper.summary(anyMap())).thenReturn(summary(2));
        when(mapper.list(anyMap())).thenReturn(List.of(event(1, "Meeting", "Hall")));
        assertEquals("500", assertThrows(CustomException.class, () -> analytics.exportData(
                true, 2, "", "", "", "", 500)).getCode());
    }

    @Test
    void emptyResultProducesCsvHeaderAndValidPdf() throws Exception {
        when(mapper.summary(anyMap())).thenReturn(summary(0));
        ExportData empty = analytics.exportData(true, 2, "", "", "", "", 500);
        verify(mapper, never()).list(anyMap());

        String csv = new String(exports.csv(empty), StandardCharsets.UTF_8);
        assertEquals(1, csv.lines().count());
        assertTrue(csv.contains("Event ID"));
        assertTrue(csv.contains("Completed tasks"));

        try (PDDocument document = Loader.loadPDF(exports.pdf(empty, true, "", "", "", ""))) {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    void csvPreservesUnicodeQuotesCommasAndLineBreaks() {
        ExportData data = new ExportData(summary(1),
                List.of(event(1, "社区活动, \"Meeting\"\nSession", "大厅")));
        byte[] bytes = exports.csv(data);
        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\"社区活动, \"\"Meeting\"\"\nSession\""));
        assertTrue(csv.contains("\"大厅\""));
        assertTrue(csv.endsWith("\r\n"));
    }

    @Test
    void csvNeutralizesSpreadsheetFormulas() {
        List<Map<String, Object>> rows = List.of(
                event(1, "=HYPERLINK(\"url\")", "  +123"),
                event(2, "\t@SUM(1,2)", "-1+2"),
                event(3, "＝1+1", "Normal location"));
        String csv = new String(exports.csv(new ExportData(summary(3), rows)), StandardCharsets.UTF_8);

        assertTrue(csv.contains("\"'=HYPERLINK"));
        assertTrue(csv.contains("\"'  +123\""));
        assertTrue(csv.contains("\"'\t@SUM"));
        assertTrue(csv.contains("\"'-1+2\""));
        assertTrue(csv.contains("\"'＝1+1\""));
        assertTrue(csv.contains("\"Normal location\""));
    }

    @Test
    void pdfSupportsMultiplePagesAndLongEventTitles() throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            rows.add(event(i, "Community briefing ".repeat(8), "Meeting venue ".repeat(8)));
        }
        byte[] pdf = exports.pdf(new ExportData(summary(40), rows), true,
                "Community", "PUBLISHED", "2027-01-01", "2027-01-31");
        assertTrue(new String(pdf, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-"));
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertTrue(document.getNumberOfPages() > 1);
            for (int i = 0; i < document.getNumberOfPages(); i++) {
                assertTrue(document.getPage(i).getMediaBox().getWidth()
                        > document.getPage(i).getMediaBox().getHeight());
            }
        }
    }

    @Test
    void unauthorizedAccountsAndInvalidFormatsCannotDownload() {
        assertEquals("403", assertThrows(CustomException.class, () -> controller.download(
                "csv", "", "", "", "", request("USER", 9))).getCode());
        assertEquals("403", assertThrows(CustomException.class, () -> controller.download(
                "pdf", "", "", "", "", new MockHttpServletRequest())).getCode());
        assertEquals("400", assertThrows(CustomException.class, () -> controller.download(
                "xlsx", "", "", "", "", request("ADMIN", 2))).getCode());
        verifyNoInteractions(mapper, phase5);
    }

    @Test
    void downloadReturnsAttachmentAndRecordsAudit() throws Exception {
        when(mapper.summary(anyMap())).thenReturn(summary(1));
        when(mapper.list(anyMap())).thenReturn(List.of(event(1, "Meeting", "Hall")));
        MockHttpServletRequest request = request("STAFF", 7);
        ResponseEntity<byte[]> result = controller.download("csv", "", "", "", "", request);

        assertNotNull(result.getBody());
        assertEquals("text/csv", result.getHeaders().getContentType().getType()
                + "/" + result.getHeaders().getContentType().getSubtype());
        assertEquals("attachment; filename=\"event-analytics.csv\"",
                result.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("private, no-store", result.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
        verify(phase5).audit(request, "EVENT_ANALYTICS_EXPORT", "community_event", null,
                "format=csv, rows=1");
        verify(mapper).summary(argThat(filters -> Boolean.FALSE.equals(filters.get("admin"))
                && Integer.valueOf(7).equals(filters.get("viewerId"))));
    }
}
