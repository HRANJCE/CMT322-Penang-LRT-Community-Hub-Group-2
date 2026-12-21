package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventRegistrationMapper;
import com.example.mapper.EventAttendanceMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.List;

@Service
public class EventRegistrationService {

    @Resource
    private CommunityEventService events;

    @Resource
    private CommunityEventMapper eventMapper;

    @Resource
    private EventRegistrationMapper mapper;
    @Resource private EventAttendanceMapper attendanceMapper;
    @Resource private EventAttendanceService attendance;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void register(int eventId, int userId) {
        // Lock the event before reading seats or changing registrations.
        events.requireEvent(eventId);
        Map<String, Object> event = eventMapper.registrationDetails(eventId);
        CommunityEventService.requireRegistrationFields(event);
        if (!"PUBLISHED".equals(event.get("status"))) {
            throw new CustomException("404", "Event not found");
        }
        String status = mapper.status(eventId, userId);
        if ("REGISTERED".equals(status)) {
            throw new CustomException("409", "Already registered for this event");
        }
        int capacity = ((Number) event.get("capacity")).intValue();
        LocalDateTime currentTime = now();
        if (capacity == 0 || event.get("registrationDeadline") == null
                || !currentTime.isBefore(date(event, "registrationDeadline"))
                || !currentTime.isBefore(date(event, "startTime"))) {
            throw new CustomException("409", "Event registration is closed");
        }
        if (((Number) event.get("registeredCount")).longValue() >= capacity) {
            throw new CustomException("409", "Event is full");
        }
        attendance.requireSchema();
        if ("CANCELLED".equals(status)) {
            mapper.reactivate(eventId, userId);
            attendanceMapper.revoke(eventId,userId);
        } else {
            mapper.create(eventId, userId);
        }
        attendance.issue(eventId,userId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancel(int eventId, int userId) {
        events.requireEvent(eventId);
        Map<String, Object> event = eventMapper.registrationDetails(eventId);
        CommunityEventService.requireRegistrationFields(event);
        if (!now().isBefore(date(event, "startTime"))) {
            throw new CustomException("409", "Registration cancellation is closed");
        }
        attendance.requireSchema();
        if (attendanceMapper.hasCheckedIn(eventId,userId)>0)
            throw new CustomException("409","Checked-in registration cannot be cancelled");
        if (mapper.cancel(eventId, userId) != 1) {
            throw new CustomException("404", "Active registration not found");
        }
        attendanceMapper.revoke(eventId,userId);
    }

    public Map<String, Object> mine(int userId, int pageNum, int pageSize) {
        long offset = offset(pageNum, pageSize);
        events.requireRegistrationSchema();
        attendance.requireSchema();
        return Map.of("total", mapper.countMine(userId), "list", mapper.mine(userId, pageSize, offset));
    }

    public List<Map<String, Object>> status(int userId, List<Integer> eventIds) {
        if (eventIds == null || eventIds.isEmpty() || eventIds.size() > 50
                || eventIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new CustomException("400", "Invalid event search");
        }
        events.requireRegistrationSchema();
        attendance.requireSchema();
        return mapper.personalStatus(userId, eventIds.stream().distinct().toList());
    }

    public Map<String, Object> roster(int eventId, int pageNum, int pageSize) {
        long offset = offset(pageNum, pageSize);
        events.requireRegistrationSchema();
        attendance.requireSchema();
        return Map.of("total", mapper.countRoster(eventId), "list", mapper.roster(eventId, pageSize, offset));
    }

    private long offset(int pageNum, int pageSize) {
        if (pageNum < 1 || pageSize < 1 || pageSize > 50) {
            throw new CustomException("400", "Invalid event search");
        }
        return (long) (pageNum - 1) * pageSize;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"));
    }

    private LocalDateTime date(Map<String, Object> event, String key) {
        return LocalDateTime.parse(event.get(key).toString().replace(' ', 'T'));
    }
}
