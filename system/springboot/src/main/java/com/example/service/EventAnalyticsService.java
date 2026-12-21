package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventAnalyticsMapper;
import com.example.mapper.EventLogisticsMapper;
import com.example.mapper.EventAttendanceMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class EventAnalyticsService {

    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "CANCELLED");
    private static final List<String> COUNT_FIELDS = List.of("capacity", "registeredCount", "cancelledCount", "checkedInCount",
            "committeeCount", "taskCount", "pendingCount", "inProgressCount", "completedCount");
    private static final List<String> SUMMARY_FIELDS = List.of("totalEvents", "draftEvents",
            "publishedEvents", "cancelledEvents");

    @Resource
    private EventAnalyticsMapper mapper;

    @Resource
    private CommunityEventMapper eventMapper;

    @Resource
    private EventLogisticsMapper logisticsMapper;

    @Resource private EventAttendanceMapper attendanceMapper;

    // Read totals and the selected page from the same database snapshot.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> overview(boolean admin, int viewerId, String keyword, String status,
                                        String fromDate, String toDate, int pageNum, int pageSize) {
        Map<String, Object> filters = filters(admin, viewerId, keyword, status, fromDate, toDate);
        if (pageNum < 1 || pageSize < 1 || pageSize > 50) {
            throw new CustomException("400", "Invalid event search");
        }
        filters.put("limit", pageSize);
        filters.put("offset", (long) (pageNum - 1) * pageSize);

        Map<String, Object> summary = readSummary(filters);
        long total = ((Number) summary.get("totalEvents")).longValue();
        List<Map<String, Object>> rows = total == 0 ? List.of() : mapper.list(filters);
        for (Map<String, Object> row : rows) {
            requireCounts(row, COUNT_FIELDS);
        }
        return Map.of("summary", summary, "total", total, "list", rows);
    }

    public record ExportData(Map<String, Object> summary, List<Map<String, Object>> rows) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExportData exportData(boolean admin, int viewerId, String keyword, String status,
                                 String fromDate, String toDate, int maxRows) {
        Map<String, Object> filters = filters(admin, viewerId, keyword, status, fromDate, toDate);
        Map<String, Object> summary = readSummary(filters);
        long total = ((Number) summary.get("totalEvents")).longValue();
        if (total > maxRows) {
            throw new CustomException("400", "Too many events to export. Narrow the filters.");
        }

        filters.put("limit", (int) total);
        filters.put("offset", 0L);
        List<Map<String, Object>> rows = total == 0 ? List.of() : mapper.list(filters);
        if (rows.size() != total) {
            throw new CustomException("500", "Event analytics data is incomplete");
        }
        for (Map<String, Object> row : rows) {
            requireCounts(row, COUNT_FIELDS);
        }
        return new ExportData(summary, rows);
    }

    private Map<String, Object> readSummary(Map<String, Object> filters) {
        requireSchema();
        Map<String, Object> summary = mapper.summary(filters);
        requireCounts(summary, SUMMARY_FIELDS);
        requireCounts(summary, COUNT_FIELDS);
        return summary;
    }

    private Map<String, Object> filters(boolean admin, int viewerId, String keyword, String status,
                                        String fromDate, String toDate) {
        if (viewerId <= 0) {
            throw new CustomException("403", "Staff access required");
        }
        String search = keyword == null ? "" : keyword.trim();
        if (search.length() > 120) {
            throw new CustomException("400", "Invalid event search");
        }
        if (status == null || (!status.isEmpty() && !STATUSES.contains(status))) {
            throw new CustomException("400", "Invalid event status");
        }

        LocalDate from = date(fromDate);
        LocalDate to = date(toDate);
        if (from != null && to != null && from.isAfter(to)) {
            throw new CustomException("400", "Invalid analytics date range");
        }

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("admin", admin);
        filters.put("viewerId", viewerId);
        filters.put("keyword", search);
        filters.put("status", status);
        filters.put("fromTime", from == null ? null : from + " 00:00:00");
        filters.put("toTime", to == null ? null : to + " 23:59:59");
        return filters;
    }

    private LocalDate date(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.getYear() < 1000 || date.getYear() > 9999 || value.length() != 10) {
                throw new CustomException("400", "Invalid analytics date range");
            }
            return date;
        } catch (DateTimeParseException e) {
            throw new CustomException("400", "Invalid analytics date range");
        }
    }

    private void requireSchema() {
        if (eventMapper.registrationSchemaColumnCount() != 8) {
            throw new CustomException("503", "Event registration database has not been initialized");
        }
        if (attendanceMapper.schemaColumns() != 6) {
            throw new CustomException("503", "Attendance database has not been initialized");
        }
        if (logisticsMapper.schemaColumnCount() != 14) {
            throw new CustomException("503", "Event logistics database has not been initialized");
        }
    }

    private void requireCounts(Map<String, Object> row, List<String> fields) {
        for (String field : fields) {
            if (row == null || !(row.get(field) instanceof Number)) {
                throw new CustomException("500", "Event analytics data is incomplete");
            }
        }
    }
}
