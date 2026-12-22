package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventAttendanceMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class EventAttendanceService {
    public static final String PREFIX = "LRT-PASS:";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource private CommunityEventService events;
    @Resource private CommunityEventMapper eventMapper;
    @Resource private EventAttendanceMapper mapper;

    public void requireSchema() {
        if (mapper.schemaColumns() != 6)
            throw new CustomException("503", "Attendance database has not been initialized");
    }

    // All writers (registration, cancellation, event changes, check-in) lock
    // the event first. A pass is stable until cancellation, not a login token.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String,Object> issue(int eventId,int userId) {
        requireSchema();
        events.requireEvent(eventId);
        Map<String,Object> event = eventMapper.registrationDetails(eventId);
        if (!"PUBLISHED".equals(event.get("status")))
            throw new CustomException("409", "Event is not published");
        Integer id = mapper.activeRegistration(eventId,userId);
        if (id == null || id <= 0) throw new CustomException("404", "Active registration not found");
        String token = mapper.existingToken(id);
        if (token == null) {
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            token = HexFormat.of().formatHex(bytes);
            mapper.insertPass(id,token);
        }
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("eventId",eventId);
        result.put("title",event.get("title"));
        result.put("venue",event.get("venue"));
        result.put("startTime",event.get("startTime"));
        result.put("endTime",event.get("endTime"));
        result.put("passCode",PREFIX+token);
        result.put("checkedInAt",mapper.receipt(id).get("checkedInAt"));
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String,Object> scan(int eventId,String code,String role,int actor) {
        if (!"STAFF".equals(role) || actor <= 0)
            throw new CustomException("403", "Staff access required");
        requireSchema();
        if (code == null || !code.matches("LRT-PASS:[0-9a-f]{64}"))
            throw new CustomException("400", "Invalid event pass");
        events.requireEvent(eventId);
        authorize(eventId,role,actor);
        Map<String,Object> event = eventMapper.registrationDetails(eventId);
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"));
        if (!"PUBLISHED".equals(event.get("status")) || now.isBefore(date(event,"startTime"))
                || !now.isBefore(date(event,"endTime")))
            throw new CustomException("409", "Event check-in is not open");
        Integer id = mapper.match(eventId,code.substring(PREFIX.length()));
        if (id == null || id <= 0) throw new CustomException("404", "Pass is not valid for this event");
        boolean first = mapper.checkIn(id,role,actor) == 1;
        Map<String,Object> receipt = new LinkedHashMap<>(mapper.receipt(id));
        receipt.put("alreadyCheckedIn",!first);
        return receipt;
    }

    @Transactional(readOnly = true,isolation = Isolation.REPEATABLE_READ)
    public Map<String,Object> listing(String role,int actor,String keyword,int page,int size) {
        requireTeam(role,actor);
        requireSchema();
        keyword = keyword == null ? "" : keyword.trim();
        if (keyword.length()>120) throw new CustomException("400","Invalid event search");
        long offset = offset(page,size);
        boolean admin = "ADMIN".equals(role);
        return Map.of("total",mapper.eventCount(admin,actor,keyword),
                "list",mapper.events(admin,actor,keyword,size,offset));
    }

    @Transactional(readOnly = true,isolation = Isolation.REPEATABLE_READ)
    public Map<String,Object> roster(int eventId,String role,int actor,int page,int size) {
        requireTeam(role,actor);
        requireSchema();
        authorize(eventId,role,actor);
        Map<String,Object> event = eventMapper.registrationDetails(eventId);
        if (event == null || "DRAFT".equals(event.get("status")))
            throw new CustomException("404","Event not found");
        long offset = offset(page,size);
        return Map.of("event", Map.of("id", eventId, "title", event.get("title"),
                        "startTime", event.get("startTime"), "endTime", event.get("endTime")),
                "summary",mapper.counts(eventId),"list",mapper.roster(eventId,size,offset));
    }

    private void authorize(int eventId,String role,int actor) {
        if (!"ADMIN".equals(role) && mapper.assigned(eventId,actor)!=1)
            throw new CustomException("403","Event attendance access denied");
    }
    private void requireTeam(String role,int actor) {
        if (actor<=0 || !("ADMIN".equals(role)||"STAFF".equals(role)))
            throw new CustomException("403","Staff access required");
    }
    private long offset(int page,int size) {
        if(page<1||size<1||size>50) throw new CustomException("400","Invalid event search");
        return (long)(page-1)*size;
    }
    private LocalDateTime date(Map<String,Object> event,String field) {
        return LocalDateTime.parse(event.get(field).toString().replace(' ','T'));
    }
}
