package com.example.controller;

import com.example.exception.CustomException;
import com.example.service.EventAnalyticsExportService;
import com.example.service.EventAnalyticsService;
import com.example.service.EventAnalyticsService.ExportData;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

@RestController
@RequestMapping({"/lrt/events/analytics/export", "/lrt/events/management/export"})
public class EventAnalyticsExportController {

    @Resource
    private EventAnalyticsService analytics;

    @Resource
    private EventAnalyticsExportService exports;

    @Resource
    private Phase5Service phase5;

    @GetMapping("/{format}")
    public ResponseEntity<byte[]> download(@PathVariable String format,
                                           @RequestParam(defaultValue = "") String keyword,
                                           @RequestParam(defaultValue = "") String status,
                                           @RequestParam(defaultValue = "") String fromDate,
                                           @RequestParam(defaultValue = "") String toDate,
                                           HttpServletRequest request) throws IOException {
        Object role = request.getAttribute("authenticatedRole");
        if (!("ADMIN".equals(role) || "STAFF".equals(role))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Staff access required");
        }
        if (!"csv".equals(format) && !"pdf".equals(format)) {
            throw new CustomException("400", "Invalid export format");
        }

        boolean admin = "ADMIN".equals(role);
        boolean csv = "csv".equals(format);
        int limit = csv ? EventAnalyticsExportService.CSV_LIMIT : EventAnalyticsExportService.PDF_LIMIT;
        ExportData data = analytics.exportData(admin, id, keyword, status, fromDate, toDate, limit);
        byte[] bytes = csv ? exports.csv(data)
                : exports.pdf(data, admin, keyword, status, fromDate, toDate);

        phase5.audit(request, "EVENT_ANALYTICS_EXPORT", "community_event", null,
                "format=" + format + ", rows=" + data.rows().size());

        MediaType type = csv ? MediaType.parseMediaType("text/csv;charset=UTF-8") : MediaType.APPLICATION_PDF;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"event-analytics." + format + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(bytes);
    }
}
