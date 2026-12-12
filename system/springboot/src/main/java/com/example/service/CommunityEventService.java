package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
public class CommunityEventService {

    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "CANCELLED");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");

    @Resource
    private CommunityEventMapper mapper;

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
        long total = mapper.count(status, search);
        long offset = (long) (pageNum - 1) * pageSize;
        return Map.of("total", total, "list", mapper.list(status, search, pageSize, offset));
    }

    @Transactional
    public int add(Map<String, Object> body) {
        Map<String, Object> row = validate(body);
        mapper.create(row);
        return ((Number) row.get("id")).intValue();
    }

    @Transactional
    public void update(int id, Map<String, Object> body) {
        Map<String, Object> row = validate(body);
        requireEvent(id);
        row.put("id", id);
        mapper.update(row);
    }

    @Transactional
    public void delete(int id) {
        requireEvent(id);
        mapper.delete(id);
    }

    private void requireEvent(int id) {
        if (id <= 0 || mapper.lockById(id) == null) {
            throw new CustomException("404", "Event not found");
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
        row.put("status", status);
        return row;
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
