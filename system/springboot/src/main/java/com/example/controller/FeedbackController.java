package com.example.controller;

import com.example.common.Result;
import com.example.common.MutiaraStations;
import com.example.exception.CustomException;
import com.example.mapper.*;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.math.BigDecimal;

@RestController
@RequestMapping("/lrt/feedback")
public class FeedbackController {

    @Resource
    private FeedbackMapper mapper;

    @Resource
    private StationFeedbackMapper stationFeedback;

    @Resource
    private FeedbackLocaleMapper localeMapper;

    @Resource
    private FeedbackMapMapper mapMapper;

    @Resource
    private ConstructionMapper construction;

    @Resource
    private Phase5Service phase5;
    private static final Set<String> CATEGORIES = Set.of("ROAD_ACCESS", "PEDESTRIAN", "NOISE",
            "BUSINESS_ACCESS", "SAFETY", "OTHER");
    private static final Set<String> STATUSES = Set.of("SUBMITTED", "UNDER_REVIEW", "IN_PROGRESS",
            "RESOLVED", "CLOSED");

    private String lang(HttpServletRequest req) {
        String v = req.getHeader("X-Language");
        if (v == null) {
            return "en";
        }
        v = v.toLowerCase(Locale.ROOT);
        return v.startsWith("zh") ? "zh" : v.startsWith("ms") ? "ms" : "en";
    }

    private static String str(Object val) {
        return val == null ? "" : val.toString().trim();
    }

    private void logHistory(int id, String oldStatus, String status, String note, String role, String locale) {
        Map<String, Object> event = new HashMap<>();
        event.put("feedbackId", id);
        event.put("oldStatus", oldStatus);
        event.put("newStatus", status);
        event.put("note", note);
        event.put("operatorRole", role);
        mapper.log(event);
        localeMapper.history(((Number)event.get("id")).intValue(), locale);
    }

    @PostMapping("/submit")
    @Transactional
    public Result submit(@RequestBody Map<String, Object> input, HttpServletRequest request) {
        if (!"USER".equals(Phase5Service.role(request))) {
            throw new CustomException("403", "Please use a community account");
        }
        String title = str(input.get("title"));
        String desc = str(input.get("description"));
        String location = str(input.get("location"));
        String category = str(input.get("category"));
        if (title.isBlank() || desc.isBlank() || location.isBlank() || title.length() > 160 ||
                location.length() > 180 || desc.length() > 5000 || !CATEGORIES.contains(category)) {
            throw new CustomException("400", "Please complete valid feedback details");
        }
        Integer constructionId = null;
        if (input.get("constructionId") != null && !str(input.get("constructionId")).isBlank()) {
            try {
                constructionId = Integer.valueOf(str(input.get("constructionId")));
            } catch (NumberFormatException e) {
                throw new CustomException("400", "Invalid construction ID");
            }
            if (construction.byId(constructionId) == null) {
                throw new CustomException("400", "Construction item not found");
            }
        }
        Map<String, Object> row = new HashMap<>();
        row.put("title", title);
        row.put("description", desc);
        row.put("location", location);
        row.put("category", category);
        row.put("constructionId", constructionId);
        row.put("userId", Phase5Service.id(request));
        mapper.create(row);
        int id = ((Number) row.get("id")).intValue();

        String stationCode = MutiaraStations.normalize(str(input.get("stationCode")));
        boolean shareStationPublic = Boolean.TRUE.equals(input.get("shareStationPublic"));

        if (!stationCode.isEmpty()) {
            if (!MutiaraStations.valid(stationCode)) {
                throw new CustomException("400", "Invalid station code");
            }
            stationFeedback.create(id, stationCode, shareStationPublic);
        } else if (shareStationPublic) {
            throw new CustomException("400", "Choose a station before sharing station feedback");
        }

        Object rawLat = input.get("latitude");
        Object rawLng = input.get("longitude");
        if (rawLat != null || rawLng != null) {
            if (rawLat == null || rawLng == null) {
                throw new CustomException("400", "Both coordinates are required");
            }
            try {
                BigDecimal lat = new BigDecimal(String.valueOf(rawLat));
                BigDecimal lng = new BigDecimal(String.valueOf(rawLng));
                if (lat.compareTo(BigDecimal.valueOf(-90)) < 0 || lat.compareTo(BigDecimal.valueOf(90)) > 0 ||
                        lng.compareTo(BigDecimal.valueOf(-180)) < 0 ||
                        lng.compareTo(BigDecimal.valueOf(180)) > 0) {
                    throw new CustomException("400", "Invalid coordinates");
                }
                mapMapper.create(id, lat, lng, Boolean.TRUE.equals(input.get("showOnMap")));
            } catch (NumberFormatException e) {
                throw new CustomException("400", "Invalid coordinates");
            }
        } else if (Boolean.TRUE.equals(input.get("showOnMap"))) {
            throw new CustomException("400", "Select a map location before publishing");
        }
        phase5.attach(id, Phase5Service.id(request), input.get("attachmentIds"));
        localeMapper.author(id, lang(request));
        logHistory(id, null, "SUBMITTED", "Feedback received", "USER", "en");
        phase5.team("New community feedback", "Case #" + id + ": " + title, id);
        phase5.audit(request, "FEEDBACK_SUBMIT", "community_feedback", id, null);
        return Result.success(Map.of("id", id));
    }

    @GetMapping("/mine")
    public Result mine(HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        return Result.success(mapper.mine(Phase5Service.id(req)));
    }

    @GetMapping("/admin/list")
    public Result all(HttpServletRequest req, @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize, @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String category, @RequestParam(defaultValue = "") String keyword) {
        phase5.requireStaff(req);
        pageNum = Math.max(1, pageNum);
        pageSize = Math.max(1, Math.min(pageSize, 100));
        if (!status.isEmpty() && !STATUSES.contains(status)) {
            throw new CustomException("400", "Invalid status");
        }
        if (!category.isEmpty() && !CATEGORIES.contains(category)) {
            throw new CustomException("400", "Invalid category");
        }
        keyword = keyword.trim();
        if (keyword.length() > 100) {
            throw new CustomException("400", "Search too long");
        }
        return Result.success(Map.of("records", mapper.filtered(status, category, keyword,
                pageSize, (pageNum - 1) * pageSize), "total", mapper.filteredCount(status,
                category, keyword), "pageNum", pageNum, "pageSize", pageSize));
    }

    @GetMapping("/history/{id}")
    public Result history(@PathVariable int id, HttpServletRequest req) {
        Map<String, Object> found = mapper.byId(id);
        if (found == null) {
            throw new CustomException("404", "Feedback not found");
        }
        if (!Phase5Service.staff(req) && !("USER".equals(Phase5Service.role(req)) &&
                ((Number)found.get("userId")).intValue() == Phase5Service.id(req))) {
            throw new CustomException("403", "Not your feedback");
        }
        return Result.success(mapper.history(id));
    }

    @GetMapping("/{id}/attachments")
    public Result attachments(@PathVariable int id, HttpServletRequest req) {
        return Result.success(phase5.attachments(id, req, mapper));
    }

    @PutMapping("/reply/{id}")
    @Transactional
    public Result residentReply(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        if (((Number)row.get("userId")).intValue() != Phase5Service.id(req)) {
            throw new CustomException("403", "Not your feedback");
        }
        String note = str(body.get("reply"));
        if (note.isBlank() || note.length() > 5000) {
            throw new CustomException("400", "Reply must contain 1-5000 characters");
        }
        String old = str(row.get("status"));
        String status = Set.of("RESOLVED", "CLOSED").contains(old) ? "UNDER_REVIEW" : old;
        if (!old.equals(status)) {
            mapper.reopen(id, status);
        }
        logHistory(id, old, status, note, "USER", lang(req));
        phase5.team("Resident replied", "Case #" + id + " received an additional reply", id);
        phase5.audit(req, "FEEDBACK_REPLY", "community_feedback", id, null);
        return Result.success();
    }

    @PutMapping("/admin/status/{id}")
    @Transactional
    public Result status(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        phase5.requireStaff(req);
        Map<String, Object> old = mapper.byId(id);
        if (old == null) {
            throw new CustomException("404", "Feedback not found");
        }
        String status = str(body.get("status"));
        String reply = str(body.get("reply"));
        if (!STATUSES.contains(status) || reply.length() > 5000 || reply.isBlank()) {
            throw new CustomException("400", "Select status and provide a response");
        }
        mapper.changeStatus(id, status, reply);
        localeMapper.reply(id, lang(req));
        logHistory(id, str(old.get("status")), status, reply, Phase5Service.role(req), lang(req));
        phase5.resident(((Number)old.get("userId")).intValue(), "Case update",
                "Case #" + id + " status: " + status, id);
        phase5.audit(req, "FEEDBACK_STATUS", "community_feedback", id, str(old.get("status")) + " -> " + status);
        return Result.success();
    }

    @GetMapping("/admin/stats")
    public Result stats(HttpServletRequest req) {
        phase5.requireStaff(req);
        return Result.success(Map.of("totalFeedback", mapper.total(), "pendingFeedback", mapper.pending()));
    }
}
