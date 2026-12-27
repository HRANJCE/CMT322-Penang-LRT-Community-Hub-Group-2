package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;

@Service
public class CommunityEventService {

    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "CANCELLED");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    @Resource
    private CommunityEventMapper mapper;
    @Resource private EventTranslationService translations;

    public Map<String, Object> listPublic(String keyword, int pageNum, int pageSize) {
        return list("PUBLISHED", keyword, pageNum, pageSize);
    }

    public Map<String, Object> listAdmin(String status, String keyword, int pageNum, int pageSize) {
        if (status == null || (!status.isEmpty() && !STATUSES.contains(status))) {
            throw new CustomException("400", "Invalid event status");
        }
        return list(status, keyword, pageNum, pageSize);
    }

    private Map<String, Object> list(String status, String keyword, int pageNum, int pageSize) {
        String search = keyword == null ? "" : keyword.trim();
        if (pageNum < 1 || pageSize < 1 || pageSize > 50 || search.length() > 120) {
            throw new CustomException("400", "Invalid event search");
        }
        requireRegistrationSchema();
        long total = mapper.count(status, search);
        long offset = (long) (pageNum - 1) * pageSize;
        List<Map<String, Object>> rows = mapper.list(status, search, pageSize, offset);
        for (Map<String, Object> row : rows) {
            requireRegistrationFields(row);
        }
        return Map.of("total", total, "list", rows, "registrationVersion", 3);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int add(Map<String, Object> body) {
        Map<String, Object> row = validate(body);
        requireRegistrationSchema();
        mapper.create(row);
        int id = ((Number) row.get("id")).intValue();
        verifySavedRegistration(id, row);
        if (translations != null) translations.saved(id);
        return id;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void update(int id, Map<String, Object> body) {
        Map<String, Object> row = validate(body);
        requireEvent(id);
        int active = mapper.activeCount(id);
        if ((int) row.get("capacity") < active) {
            throw new CustomException("409", "Capacity cannot be below current registrations");
        }
        if (active > 0 && "DRAFT".equals(row.get("status"))) {
            throw new CustomException("409", "Cancel the event instead of returning it to draft");
        }
        row.put("id", id);
        mapper.update(row);
        verifySavedRegistration(id, row);
        if (translations != null) translations.saved(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(int id) {
        requireEvent(id);
        if (mapper.registrationCount(id) > 0) {
            throw new CustomException("409", "Events with registration records cannot be deleted");
        }
        if (mapper.committeeTableCount() > 0 && mapper.committeeMemberCount(id) > 0) {
            throw new CustomException("409", "Remove event committee members before deleting the event");
        }
        mapper.delete(id);
    }

    void requireEvent(int id) {
        if (id <= 0) {
            throw new CustomException("404", "Event not found");
        }
        requireRegistrationSchema();
        if (mapper.lockById(id) == null) {
            throw new CustomException("404", "Event not found");
        }
    }

    void requireRegistrationSchema() {
        if (mapper.registrationSchemaColumnCount() != 8) {
            throw new CustomException("503", "Event registration database has not been initialized");
        }
    }

    private void verifySavedRegistration(int id, Map<String, Object> expected) {
        // Read the stored settings before reporting a successful save.
        Map<String, Object> saved = mapper.registrationDetails(id);
        requireRegistrationFields(saved);
        if (((Number) saved.get("capacity")).intValue() != (int) expected.get("capacity")
                || !Objects.equals(saved.get("registrationDeadline"), expected.get("registrationDeadline"))) {
            throw new CustomException("500", "Event registration settings were not saved");
        }
    }

    static void requireRegistrationFields(Map<String, Object> row) {
        if (row == null || !(row.get("capacity") instanceof Number capacity)
                || !(row.get("registeredCount") instanceof Number)
                || !(row.get("registrationOpen") instanceof Number)
                || (capacity.intValue() > 0 && !(row.get("registrationDeadline") instanceof String))) {
            throw new CustomException("500", "Event registration data is incomplete");
        }
    }

    private Map<String, Object> validate(Map<String, Object> body) {
        if (body == null) {
            throw new CustomException("400", "Invalid event details");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("title", text(body, "title", 180));
        row.put("venue", text(body, "venue", 160));
        row.put("description", text(body, "description", 5000));
        String status = text(body, "status", 16);
        if (!STATUSES.contains(status)) {
            throw new CustomException("400", "Invalid event status");
        }
        LocalDateTime start = date(body, "startTime");
        LocalDateTime end = date(body, "endTime");
        if (!end.isAfter(start)) {
            throw new CustomException("400", "Event end must follow start");
        }
        row.put("startTime", start.format(DATE_FORMAT));
        row.put("endTime", end.format(DATE_FORMAT));
        int capacity = capacity(body);
        row.put("capacity", capacity);
        if (capacity > 0) {
            if (!(body.get("registrationDeadline") instanceof String deadlineText) || deadlineText.isBlank()) {
                throw new CustomException("400", "Registration deadline must not follow event start");
            }
            LocalDateTime deadline = date(body, "registrationDeadline");
            if (deadline.isAfter(start)) {
                throw new CustomException("400", "Registration deadline must not follow event start");
            }
            row.put("registrationDeadline", deadline.format(DATE_FORMAT));
        } else {
            row.put("registrationDeadline", null);
        }
        row.put("status", status);
        return row;
    }

    private int capacity(Map<String, Object> body) {
        Object value = body.getOrDefault("capacity", 0);
        if (!(value instanceof Number number)
                || number.doubleValue() != number.intValue()
                || number.intValue() < 0 || number.intValue() > 100000) {
            throw new CustomException("400", "Invalid event capacity");
        }
        return number.intValue();
    }

    private String text(Map<String, Object> body, String key, int maxLength) {
        if (!(body.get(key) instanceof String value) || value.isBlank() || value.trim().length() > maxLength) {
            throw new CustomException("400", "Invalid event details");
        }
        return value.trim();
    }

    private LocalDateTime date(Map<String, Object> body, String key) {
        try {
            LocalDateTime date = LocalDateTime.parse(text(body, key, 19).replace(' ', 'T'));
            if (date.getYear() < 1000 || date.getYear() > 9999 || date.getNano() != 0) {
                throw new CustomException("400", "Invalid event date");
            }
            return date;
        } catch (DateTimeParseException e) {
            throw new CustomException("400", "Invalid event date");
        }
    }
}
