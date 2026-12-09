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
            "PENDING_APPROVAL", "RESOLVED", "CLOSED");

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

    private int version(Object raw) {
        try {
            int value = Integer.parseInt(str(raw));
            if (value >= 0) {
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new CustomException("400", "Refresh the case before submitting changes");
    }

    private void requireCurrentVersion(Map<String, Object> row, Object expected) {
        if (((Number) row.get("version")).intValue() != version(expected)) {
            throw new CustomException("409", "The case changed. Refresh and try again");
        }
    }

    private void conflict() {
        throw new CustomException("409", "The case changed. Refresh and try again");
    }

    private int logHistory(int id, String oldStatus, String status, String note,
            HttpServletRequest request, String locale, String action) {
        Map<String, Object> event = new HashMap<>();
        event.put("feedbackId", id);
        event.put("oldStatus", oldStatus);
        event.put("newStatus", status);
        event.put("note", note);
        event.put("operatorRole", Phase5Service.role(request));
        event.put("operatorId", Phase5Service.id(request));
        event.put("actionType", action);
        mapper.log(event);
        int historyId = ((Number) event.get("id")).intValue();
        localeMapper.history(historyId, locale);
        return historyId;
    }

    private boolean allowed(String role, String oldStatus, String newStatus) {
        if ("ADMIN".equals(role)) {
            return switch (oldStatus) {
                case "SUBMITTED" -> newStatus.equals("UNDER_REVIEW");
                case "UNDER_REVIEW" -> newStatus.equals("IN_PROGRESS");
                case "IN_PROGRESS" -> newStatus.equals("PENDING_APPROVAL");
                case "PENDING_APPROVAL" -> Set.of("IN_PROGRESS", "RESOLVED").contains(newStatus);
                case "RESOLVED" -> newStatus.equals("CLOSED");
                default -> false;
            };
        }
        if ("STAFF".equals(role)) {
            return switch (oldStatus) {
                case "SUBMITTED" -> newStatus.equals("UNDER_REVIEW");
                case "UNDER_REVIEW" -> newStatus.equals("IN_PROGRESS");
                case "IN_PROGRESS" -> newStatus.equals("PENDING_APPROVAL");
                default -> false;
            };
        }
        return false;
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
        boolean wantsPublication = shareStationPublic || Boolean.TRUE.equals(input.get("showOnMap"));
        if (wantsPublication) {
            mapper.requestPublication(id);
        }
        localeMapper.author(id, lang(request));
        logHistory(id, null, "SUBMITTED", "Feedback received", request, "en", "SUBMIT");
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
        if (((Number) row.get("userId")).intValue() != Phase5Service.id(req)) {
            throw new CustomException("403", "Not your feedback");
        }
        requireCurrentVersion(row, body.get("version"));
        String note = str(body.get("reply"));
        if (note.length() > 5000 || (note.isBlank() && body.get("attachmentIds") == null)) {
            throw new CustomException("400", "Add a message or attach evidence");
        }
        String old = str(row.get("status"));
        String status = Set.of("RESOLVED", "CLOSED").contains(old) ? "UNDER_REVIEW" :
                "PENDING_APPROVAL".equals(old) ? "IN_PROGRESS" : old;
        if (mapper.residentUpdate(id, old, status, version(body.get("version"))) != 1) {
            conflict();
        }
        int eventId = logHistory(id, old, status, note.isBlank() ? "Additional evidence" : note,
                req, note.isBlank() ? "en" : lang(req), "REPLY");
        int attached = phase5.attachEvidence(id, Phase5Service.id(req), body.get("attachmentIds"), eventId);
        if (note.isBlank() && attached == 0) {
            throw new CustomException("400", "Add a message or attach evidence");
        }
        phase5.teamForCase(row.get("assignedStaffId") == null ? null :
                ((Number) row.get("assignedStaffId")).intValue(),
                "Resident replied", "Case #" + id + " received additional information", id);
        phase5.audit(req, "FEEDBACK_REPLY", "community_feedback", id, "Evidence: " + attached);
        return Result.success();
    }

    @PutMapping("/confirm/{id}")
    @Transactional
    public Result residentConfirm(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        if (!"USER".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Community account required");
        }
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        if (((Number) row.get("userId")).intValue() != Phase5Service.id(req)) {
            throw new CustomException("403", "Not your feedback");
        }
        requireCurrentVersion(row, body.get("version"));
        if (!"RESOLVED".equals(row.get("status"))) {
            throw new CustomException("400", "Only resolved cases can be confirmed");
        }
        if (mapper.residentUpdate(id, "RESOLVED", "CLOSED", version(body.get("version"))) != 1) {
            conflict();
        }
        logHistory(id, "RESOLVED", "CLOSED", "Resident confirmed resolution", req, "en", "CONFIRM");
        phase5.team("Case confirmed", "Case #" + id + " was closed by the resident", id);
        phase5.audit(req, "FEEDBACK_CONFIRM", "community_feedback", id, null);
        return Result.success();
    }

    @GetMapping("/admin/staff")
    public Result staffList(HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        return Result.success(mapper.staffAccounts());
    }

    @PutMapping("/admin/claim/{id}")
    @Transactional
    public Result claim(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        if (!"STAFF".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Staff account required to claim cases");
        }
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        requireCurrentVersion(row, body.get("version"));
        if (!"SUBMITTED".equals(row.get("status")) || row.get("assignedStaffId") != null) {
            throw new CustomException("400", "Only unassigned submitted cases can be claimed");
        }
        if (mapper.claim(id, Phase5Service.id(req), version(body.get("version"))) != 1) {
            conflict();
        }
        logHistory(id, "SUBMITTED", "UNDER_REVIEW", "Case accepted", req, "en", "CLAIM");
        phase5.resident(((Number) row.get("userId")).intValue(), "Case accepted", "Case #" + id + " is under review", id);
        phase5.audit(req, "FEEDBACK_CLAIM", "community_feedback", id, null);
        return Result.success();
    }

    @PutMapping("/admin/assign/{id}")
    @Transactional
    public Result assign(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        requireCurrentVersion(row, body.get("version"));
        Integer staffId = null;
        if (body.get("staffId") != null && !str(body.get("staffId")).isBlank()) {
            try {
                staffId = Integer.valueOf(str(body.get("staffId")));
            } catch (NumberFormatException e) {
                throw new CustomException("400", "Invalid staff account");
            }
            int target = staffId;
            if (mapper.staffAccounts().stream().noneMatch(user -> ((Number) user.get("id")).intValue() == target)) {
                throw new CustomException("400", "Staff account not found");
            }
        }
        if (Set.of("RESOLVED", "CLOSED").contains(str(row.get("status")))) {
            throw new CustomException("400", "Closed or resolved cases cannot be reassigned");
        }
        if (mapper.assign(id, staffId, version(body.get("version"))) != 1) {
            conflict();
        }
        logHistory(id, str(row.get("status")), str(row.get("status")),
                staffId == null ? "Assignment cleared" : "Assigned to staff #" + staffId,
                req, "en", "ASSIGN");
        phase5.notifyAssignee(staffId, "Case assigned", "Case #" + id + " was assigned to you", id);
        phase5.audit(req, "FEEDBACK_ASSIGN", "community_feedback", id, String.valueOf(staffId));
        return Result.success();
    }

    @PutMapping("/admin/publication/{id}")
    @Transactional
    public Result publication(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        if (!"ADMIN".equals(Phase5Service.role(req))) {
            throw new CustomException("403", "Administrator permission required");
        }
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        requireCurrentVersion(row, body.get("version"));
        String decision = str(body.get("decision"));
        String note = str(body.get("note"));
        if (!Set.of("APPROVED", "REJECTED").contains(decision) || note.length() > 5000 ||
                ("REJECTED".equals(decision) && note.isBlank())) {
            throw new CustomException("400", "Provide a valid publication decision and reason");
        }
        if (mapper.publicationRequested(id) == 0 || !"PENDING".equals(row.get("publicationStatus"))) {
            throw new CustomException("400", "There is no pending public sharing request");
        }
        if (mapper.publish(id, version(body.get("version")), decision) != 1) {
            conflict();
        }
        logHistory(id, str(row.get("status")), str(row.get("status")),
                "Publication " + decision.toLowerCase(Locale.ROOT) + (note.isBlank() ? "" : ": " + note),
                req, note.isBlank() ? "en" : lang(req), "PUBLICATION");
        phase5.resident(((Number) row.get("userId")).intValue(), "Public sharing review",
                "Case #" + id + " sharing: " + decision, id);
        phase5.audit(req, "FEEDBACK_PUBLICATION", "community_feedback", id, decision);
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
        requireCurrentVersion(old, body.get("version"));
        String target = str(body.get("status"));
        String reply = str(body.get("reply"));
        String current = str(old.get("status"));
        String role = Phase5Service.role(req);
        if (!STATUSES.contains(target) || !allowed(role, current, target)) {
            throw new CustomException("403", "This role cannot make that status transition");
        }
        if ("STAFF".equals(role) && (old.get("assignedStaffId") == null ||
                ((Number) old.get("assignedStaffId")).intValue() != Phase5Service.id(req))) {
            throw new CustomException("403", "Claim or obtain assignment to this case first");
        }
        if (reply.isBlank() || reply.length() > 5000) {
            throw new CustomException("400", "Provide a response for the transition");
        }
        if (mapper.changeStatus(id, current, target, reply, version(body.get("version")), Phase5Service.id(req)) != 1) {
            conflict();
        }
        localeMapper.reply(id, lang(req));
        String action = "PENDING_APPROVAL".equals(target) ? "REQUEST_APPROVAL" :
                "PENDING_APPROVAL".equals(current) ? ("RESOLVED".equals(target) ? "APPROVE" : "REJECT") : "STATUS";
        logHistory(id, current, target, reply, req, lang(req), action);
        phase5.resident(((Number) old.get("userId")).intValue(), "Case update",
                "Case #" + id + " status: " + target, id);
        if ("PENDING_APPROVAL".equals(current) && "IN_PROGRESS".equals(target) &&
                old.get("assignedStaffId") != null) {
            phase5.notifyAssignee(((Number) old.get("assignedStaffId")).intValue(),
                    "Case returned for revision", "Case #" + id + " requires more work", id);
        }
        if ("PENDING_APPROVAL".equals(target)) {
            phase5.notifyAdministrators("Approval required",
                    "Case #" + id + " is awaiting administrator approval", id);
        }
        phase5.audit(req, "FEEDBACK_STATUS", "community_feedback", id, current + " -> " + target);
        return Result.success();
    }

    @GetMapping("/admin/stats")
    public Result stats(HttpServletRequest req) {
        phase5.requireStaff(req);
        return Result.success(Map.of("totalFeedback", mapper.total(), "pendingFeedback", mapper.pending()));
    }
}
