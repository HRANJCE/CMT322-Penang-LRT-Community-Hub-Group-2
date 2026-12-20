package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.EventLogisticsMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class EventLogisticsService {

    private static final List<String> STATUSES = List.of("PENDING", "IN_PROGRESS", "COMPLETED");
    private static final Set<String> CATEGORIES = Set.of("VENUE", "EQUIPMENT", "COMMUNICATION", "SAFETY", "TRANSPORT", "OTHER");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    @Resource
    private EventLogisticsMapper mapper;

    public Map<String, Object> events(boolean admin, int viewerId, String keyword, int pageNum, int pageSize) {
        String search = keyword == null ? "" : keyword.trim();
        if (search.length() > 120) {
            throw new CustomException("400", "Invalid event search");
        }
        long offset = offset(pageNum, pageSize);
        requireSchema();
        return Map.of("total", mapper.countEvents(search, admin, viewerId),
                "list", mapper.events(search, admin, viewerId, pageSize, offset));
    }

    public List<Map<String, Object>> staffOptions() {
        requireSchema();
        return mapper.staffOptions();
    }

    public Map<String, Object> board(int eventId, boolean admin, int viewerId, String status, int pageNum, int pageSize) {
        long offset = offset(pageNum, pageSize);
        if (status == null || (!status.isEmpty() && !STATUSES.contains(status))) {
            throw new CustomException("400", "Invalid task status");
        }
        requireSchema();
        if (!admin && mapper.memberCount(eventId, viewerId) == 0) {
            throw new CustomException("403", "Event committee access required");
        }
        Map<String, Object> event = mapper.event(eventId);
        if (event == null) {
            throw new CustomException("404", "Event not found");
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String value : STATUSES) {
            counts.put(value, 0L);
        }
        for (Map<String, Object> row : mapper.taskCounts(eventId, admin, viewerId)) {
            String value = String.valueOf(row.get("status"));
            if (counts.containsKey(value)) {
                counts.put(value, ((Number) row.get("total")).longValue());
            }
        }
        return Map.of("event", event, "members", mapper.members(eventId, admin, viewerId), "counts", counts,
                "total", mapper.countTasks(eventId, admin, viewerId, status),
                "list", mapper.tasks(eventId, admin, viewerId, status, pageSize, offset));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void addMember(int eventId, int staffId, Map<String, Object> body) {
        String duty = text(body, "duty", 100);
        lockEvent(eventId);
        if (staffId <= 0 || mapper.staffCount(staffId) == 0) {
            throw new CustomException("400", "Select a valid staff member");
        }
        if (mapper.memberCount(eventId, staffId) > 0) {
            throw new CustomException("409", "Staff member already belongs to this committee");
        }
        mapper.addMember(eventId, staffId, duty);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateMember(int eventId, int staffId, Map<String, Object> body) {
        String duty = text(body, "duty", 100);
        lockEvent(eventId);
        requireMember(eventId, staffId);
        mapper.updateMember(eventId, staffId, duty);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeMember(int eventId, int staffId) {
        lockEvent(eventId);
        requireMember(eventId, staffId);
        if (mapper.memberTaskCount(eventId, staffId) > 0) {
            throw new CustomException("409", "Reassign or remove this member's tasks first");
        }
        mapper.removeMember(eventId, staffId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int addTask(int eventId, Map<String, Object> body) {
        Map<String, Object> row = taskDetails(body);
        lockEvent(eventId);
        requireMember(eventId, (int) row.get("staffId"));
        row.put("eventId", eventId);
        mapper.addTask(row);
        return ((Number) row.get("id")).intValue();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateTask(int eventId, int taskId, Map<String, Object> body) {
        Map<String, Object> row = taskDetails(body);
        lockEvent(eventId);
        requireTask(eventId, taskId);
        requireMember(eventId, (int) row.get("staffId"));
        row.put("eventId", eventId);
        row.put("id", taskId);
        mapper.updateTask(row);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeTask(int eventId, int taskId) {
        lockEvent(eventId);
        requireTask(eventId, taskId);
        mapper.removeTask(eventId, taskId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void updateStatus(int eventId, int taskId, boolean admin, int viewerId, Map<String, Object> body) {
        String status = text(body, "status", 16);
        if (!STATUSES.contains(status)) {
            throw new CustomException("400", "Invalid task status");
        }
        lockEvent(eventId);
        if (!admin && mapper.memberCount(eventId, viewerId) == 0) {
            throw new CustomException("403", "Event committee access required");
        }
        Map<String, Object> task = requireTask(eventId, taskId);
        if (!admin && ((Number) task.get("staffId")).intValue() != viewerId) {
            throw new CustomException("403", "Only the assigned staff member can update this task");
        }
        mapper.updateStatus(eventId, taskId, status, admin, viewerId);
    }

    private void requireSchema() {
        if (mapper.schemaColumnCount() != 14) {
            throw new CustomException("503", "Event logistics database has not been initialized");
        }
    }

    private void lockEvent(int eventId) {
        requireSchema();
        if (eventId <= 0 || mapper.lockEvent(eventId) == null) {
            throw new CustomException("404", "Event not found");
        }
    }

    private void requireMember(int eventId, int staffId) {
        if (staffId <= 0 || mapper.memberCount(eventId, staffId) == 0) {
            throw new CustomException("400", "Select a committee member for this event");
        }
    }

    private Map<String, Object> requireTask(int eventId, int taskId) {
        Map<String, Object> row = taskId <= 0 ? null : mapper.task(eventId, taskId);
        if (row == null) {
            throw new CustomException("404", "Event task not found");
        }
        return row;
    }

    private Map<String, Object> taskDetails(Map<String, Object> body) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("title", text(body, "title", 180));
        row.put("description", text(body, "description", 5000));
        String category = text(body, "category", 24);
        if (!CATEGORIES.contains(category)) {
            throw new CustomException("400", "Invalid task category");
        }
        row.put("category", category);
        Object value = body.get("staffId");
        if (!(value instanceof Number number) || number.doubleValue() != number.intValue() || number.intValue() <= 0) {
            throw new CustomException("400", "Select a committee member for this event");
        }
        row.put("staffId", number.intValue());
        try {
            LocalDateTime due = LocalDateTime.parse(text(body, "dueTime", 19).replace(' ', 'T'));
            if (due.getYear() < 1000 || due.getYear() > 9999 || due.getNano() != 0) {
                throw new CustomException("400", "Invalid task due time");
            }
            row.put("dueTime", due.format(DATE_FORMAT));
        } catch (DateTimeParseException e) {
            throw new CustomException("400", "Invalid task due time");
        }
        return row;
    }

    private String text(Map<String, Object> body, String key, int maxLength) {
        if (body == null || !(body.get(key) instanceof String value)
                || value.isBlank() || value.trim().length() > maxLength) {
            throw new CustomException("400", "Invalid committee or task details");
        }
        return value.trim();
    }

    private long offset(int pageNum, int pageSize) {
        if (pageNum < 1 || pageSize < 1 || pageSize > 50) {
            throw new CustomException("400", "Invalid event search");
        }
        return (long) (pageNum - 1) * pageSize;
    }
}
