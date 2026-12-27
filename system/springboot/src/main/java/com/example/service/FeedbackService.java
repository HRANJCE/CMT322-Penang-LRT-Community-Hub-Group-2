package com.example.service;

import com.example.common.MutiaraStations;
import com.example.exception.CustomException;
import com.example.mapper.ConstructionMapper;
import com.example.mapper.FeedbackLocaleMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.StationFeedbackMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.LinkedHashSet;

@Service
public class FeedbackService {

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
    @Resource private PrivateFeedbackTranslationService translations;

    private static final Set<String> CATEGORIES = Set.of("ROAD_ACCESS", "PEDESTRIAN", "NOISE",
            "BUSINESS_ACCESS", "SAFETY", "OTHER");
    private static final Set<String> STATUSES = Set.of("SUBMITTED", "UNDER_REVIEW", "IN_PROGRESS",
            "PENDING_APPROVAL", "RESOLVED", "CLOSED");

    // Keep the case, evidence, history, notifications and audit in one transaction.
    @Transactional
    public int submit(Map<String, Object> input, HttpServletRequest request) {
        requireRole(request, "USER", "Please use a community account");
        String title = str(input.get("title"));
        String desc = str(input.get("description"));
        String location = str(input.get("location"));
        String category = str(input.get("category"));
        if (title.isBlank() || desc.isBlank() || location.isBlank() || title.length() > 160 ||
                location.length() > 180 || desc.length() > 5000 || !CATEGORIES.contains(category)) {
            throw new CustomException("400", "Please complete valid feedback details");
        }
        // Validate optional location details before inserting the case.
        Integer constructionId = constructionId(input.get("constructionId"));
        boolean shareStationPublic = Boolean.TRUE.equals(input.get("shareStationPublic"));
        boolean showOnMap = Boolean.TRUE.equals(input.get("showOnMap"));
        String stationCode = stationCode(input.get("stationCode"), shareStationPublic);
        Coordinates coordinates = coordinates(input.get("latitude"), input.get("longitude"), showOnMap);

        Map<String, Object> row = new HashMap<>();
        row.put("title", title);
        row.put("description", desc);
        row.put("location", location);
        row.put("category", category);
        row.put("constructionId", constructionId);
        row.put("userId", Phase5Service.id(request));
        mapper.create(row);
        int id = ((Number) row.get("id")).intValue();

        if (!stationCode.isEmpty()) {
            stationFeedback.create(id, stationCode, shareStationPublic);
        }
        if (coordinates != null) {
            mapMapper.create(id, coordinates.latitude(), coordinates.longitude(), showOnMap);
        }

        boolean wantsPublication = shareStationPublic || showOnMap;
        if (wantsPublication) {
            mapper.requestPublication(id);
        }
        localeMapper.author(id, lang(request));
        int historyId = logHistory(id, null, "SUBMITTED", "Feedback received", request, "en", "SUBMIT");
        phase5.attachEvidence(id, Phase5Service.id(request), input.get("attachmentIds"), historyId);
        if (showOnMap && Boolean.TRUE.equals(input.get("shareMapDetails"))) {
            logHistory(id, "SUBMITTED", "SUBMITTED", "", request, "en", "MAP_DETAILS_REQUEST");
        }
        phase5.team("New community feedback", "Case #" + id + ": " + title, id);
        phase5.audit(request, "FEEDBACK_SUBMIT", "community_feedback", id, null);
        if (translations != null) translations.saved(id);
        return id;
    }

    public List<Map<String, Object>> mine(HttpServletRequest req) {
        requireRole(req, "USER", "Community account required");
        return mapper.mine(Phase5Service.id(req));
    }

    public Map<String, Object> all(HttpServletRequest req, int pageNum, int pageSize,
            String status, String category, String keyword) {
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
        return Map.of("records", mapper.filtered(status, category, keyword,
                pageSize, (pageNum - 1) * pageSize), "total", mapper.filteredCount(status,
                category, keyword), "pageNum", pageNum, "pageSize", pageSize);
    }

    public List<Map<String, Object>> history(int id, HttpServletRequest req) {
        Map<String, Object> found = requireFeedback(id);
        if (!Phase5Service.staff(req) && !("USER".equals(Phase5Service.role(req)) &&
                ((Number) found.get("userId")).intValue() == Phase5Service.id(req))) {
            throw new CustomException("403", "Not your feedback");
        }
        return mapper.history(id);
    }

    public List<Map<String, Object>> attachments(int id, HttpServletRequest req) {
        return phase5.attachments(id, req, mapper);
    }

    @Transactional
    public void residentReply(int id, Map<String, Object> body,
            HttpServletRequest req) {
        Map<String, Object> row = requireOwnedFeedback(id, req);
        int expectedVersion = requireCurrentVersion(row, body.get("version"));
        String note = str(body.get("reply"));
        if (note.length() > 5000 || (note.isBlank() && body.get("attachmentIds") == null)) {
            throw new CustomException("400", "Add a message or attach evidence");
        }
        String old = str(row.get("status"));
        String status = Set.of("RESOLVED", "CLOSED").contains(old) ? "UNDER_REVIEW" :
                "PENDING_APPROVAL".equals(old) ? "IN_PROGRESS" : old;
        if (mapper.residentUpdate(id, old, status, expectedVersion) != 1) {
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
    }

    @Transactional
    public void residentConfirm(int id, Map<String, Object> body,
            HttpServletRequest req) {
        Map<String, Object> row = requireOwnedFeedback(id, req);
        int expectedVersion = requireCurrentVersion(row, body.get("version"));
        if (!"RESOLVED".equals(row.get("status"))) {
            throw new CustomException("400", "Only resolved cases can be confirmed");
        }
        if (mapper.residentUpdate(id, "RESOLVED", "CLOSED", expectedVersion) != 1) {
            conflict();
        }
        logHistory(id, "RESOLVED", "CLOSED", "Resident confirmed resolution", req, "en", "CONFIRM");
        phase5.team("Case confirmed", "Case #" + id + " was closed by the resident", id);
        phase5.audit(req, "FEEDBACK_CONFIRM", "community_feedback", id, null);
    }

    public List<Map<String, Object>> staffList(HttpServletRequest req) {
        requireRole(req, "ADMIN", "Administrator permission required");
        return mapper.staffAccounts();
    }

    @Transactional
    public void claim(int id, Map<String, Object> body, HttpServletRequest req) {
        requireRole(req, "STAFF", "Staff account required to claim cases");
        Map<String, Object> row = requireFeedback(id);
        int expectedVersion = requireCurrentVersion(row, body.get("version"));
        if (!"SUBMITTED".equals(row.get("status")) || row.get("assignedStaffId") != null) {
            throw new CustomException("400", "Only unassigned submitted cases can be claimed");
        }
        if (mapper.claim(id, Phase5Service.id(req), expectedVersion) != 1) {
            conflict();
        }
        logHistory(id, "SUBMITTED", "UNDER_REVIEW", "Case accepted", req, "en", "CLAIM");
        phase5.resident(((Number) row.get("userId")).intValue(), "Case accepted", "Case #" + id + " is under review", id);
        phase5.audit(req, "FEEDBACK_CLAIM", "community_feedback", id, null);
    }

    @Transactional
    public void assign(int id, Map<String, Object> body, HttpServletRequest req) {
        requireRole(req, "ADMIN", "Administrator permission required");
        Map<String, Object> row = requireFeedback(id);
        int expectedVersion = requireCurrentVersion(row, body.get("version"));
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
        if (mapper.assign(id, staffId, expectedVersion) != 1) {
            conflict();
        }
        logHistory(id, str(row.get("status")), str(row.get("status")),
                staffId == null ? "Assignment cleared" : "Assigned to staff #" + staffId,
                req, "en", "ASSIGN");
        phase5.notifyAssignee(staffId, "Case assigned", "Case #" + id + " was assigned to you", id);
        phase5.audit(req, "FEEDBACK_ASSIGN", "community_feedback", id, String.valueOf(staffId));
    }

    @Transactional
    public void publication(int id, Map<String, Object> body,
            HttpServletRequest req) {
        requireRole(req, "ADMIN", "Administrator permission required");
        Map<String, Object> row = requireFeedback(id);
        int expectedVersion = requireCurrentVersion(row, body.get("version"));
        String decision = str(body.get("decision"));
        String note = str(body.get("note"));
        if (!Set.of("APPROVED", "REJECTED").contains(decision) || note.length() > 5000 ||
                ("REJECTED".equals(decision) && note.isBlank())) {
            throw new CustomException("400", "Provide a valid publication decision and reason");
        }
        if (mapper.publicationRequested(id) == 0 || !"PENDING".equals(row.get("publicationStatus"))) {
            throw new CustomException("400", "There is no pending public sharing request");
        }
        if (mapper.publish(id, expectedVersion, decision) != 1) {
            conflict();
        }
        logHistory(id, str(row.get("status")), str(row.get("status")),
                "Publication " + decision.toLowerCase(Locale.ROOT) + (note.isBlank() ? "" : ": " + note),
                req, note.isBlank() ? "en" : lang(req), "PUBLICATION");
        if ("APPROVED".equals(decision) && Boolean.TRUE.equals(body.get("approveMapDetails"))) {
            if (mapMapper.sharingMap(id) == 0 || !"MAP_DETAILS_REQUEST".equals(mapMapper.detailState(id))) {
                throw new CustomException("400", "Map detail sharing requires resident consent");
            }
            Map<String, Object> source = mapper.translationSource(id);
            logHistory(id, str(row.get("status")), str(row.get("status")), str(source.get("staffReply")),
                    req, str(source.get("replyLang")), "MAP_DETAILS_APPROVE");
        }
        phase5.resident(((Number) row.get("userId")).intValue(), "Public sharing review",
                "Case #" + id + " sharing: " + decision, id);
        phase5.audit(req, "FEEDBACK_PUBLICATION", "community_feedback", id, decision);
    }

    // Existing users can explicitly opt in (or withdraw) without resubmitting the case.
    @Transactional
    public void requestMapDetails(int id, Map<String, Object> body, HttpServletRequest req) {
        Map<String, Object> row = requireOwnedFeedback(id, req);
        int version = requireCurrentVersion(row, body.get("version"));
        boolean consent = Boolean.TRUE.equals(body.get("consent"));
        if (!(body.get("consent") instanceof Boolean) || mapMapper.sharingMap(id) == 0
                || (consent && "REJECTED".equals(row.get("publicationStatus")))) {
            throw new CustomException("400", "Map detail sharing is not available for this case");
        }
        String current = mapMapper.detailState(id);
        if (consent && Set.of("MAP_DETAILS_REQUEST", "MAP_DETAILS_APPROVE").contains(current)) return;
        if (mapper.touchVersion(id, version) != 1) conflict();
        String status = str(row.get("status"));
        logHistory(id, status, status, "", req, "en", consent ? "MAP_DETAILS_REQUEST" : "MAP_DETAILS_HIDE");
        phase5.audit(req, consent ? "MAP_DETAILS_REQUEST" : "MAP_DETAILS_HIDE", "community_feedback", id, null);
        if (consent) phase5.notifyAdministrators("Public map details", "Case #" + id + " requests detailed map sharing", id);
    }

    @Transactional
    public void approveMapDetails(int id, Map<String, Object> body, HttpServletRequest req) {
        requireRole(req, "ADMIN", "Administrator permission required");
        Map<String, Object> row = requireFeedback(id);
        int version = requireCurrentVersion(row, body.get("version"));
        String state = mapMapper.detailState(id);
        boolean approve = Boolean.TRUE.equals(body.get("approve"));
        if (!(body.get("approve") instanceof Boolean) || mapMapper.sharingMap(id) == 0
                || !"APPROVED".equals(row.get("publicationStatus"))
                || (approve && !Set.of("MAP_DETAILS_REQUEST", "MAP_DETAILS_APPROVE").contains(state))) {
            throw new CustomException("400", "Map detail sharing requires resident consent and an approved pin");
        }
        if (mapper.touchVersion(id, version) != 1) conflict();
        String status = str(row.get("status"));
        // Copy ONLY the explicitly reviewed official response, never private follow-up history.
        Map<String, Object> source = mapper.translationSource(id);
        String publicReply = approve ? str(source.get("staffReply")) : "";
        logHistory(id, status, status, publicReply, req,
                approve ? str(source.get("replyLang")) : "en", approve ? "MAP_DETAILS_APPROVE" : "MAP_DETAILS_HIDE");
        phase5.audit(req, approve ? "MAP_DETAILS_APPROVE" : "MAP_DETAILS_HIDE", "community_feedback", id, null);
    }

    // Explicitly review any number of original staff/admin replies, including
    // already-existing responses. Only case-bound history IDs can be published.
    @Transactional
    public void publishMapReplies(int id, Map<String, Object> body, HttpServletRequest req) {
        requireRole(req, "ADMIN", "Administrator permission required");
        Map<String, Object> row = requireFeedback(id);
        int version = requireCurrentVersion(row, body.get("version"));
        if (!"APPROVED".equals(row.get("publicationStatus")) || mapMapper.sharingMap(id) == 0
                || !"MAP_DETAILS_APPROVE".equals(mapMapper.detailState(id))) {
            throw new CustomException("403", "Map response publication requires an approved detailed pin and administrator access");
        }
        if (!(body.get("publish") instanceof Boolean publish)
                || !(body.get("replyIds") instanceof List<?> raw) || raw.isEmpty() || raw.size() > 1000) {
            throw new CustomException("400", "Select valid official responses");
        }
        Set<Long> ids = new LinkedHashSet<>();
        try {
            for (Object value : raw) {
                long replyId = Long.parseLong(str(value));
                if (replyId <= 0 || !ids.add(replyId)) throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            throw new CustomException("400", "Select valid official responses");
        }
        List<Map<String, Object>> events = mapMapper.publicReplyEvents(id);
        Set<Long> eligible = new HashSet<>();
        if (publish) {
            for (Map<String, Object> event : events)
                if (PublicMapReplyHistory.isOfficialReply(event)) eligible.add(((Number) event.get("id")).longValue());
        } else {
            for (Map<String, Object> event : PublicMapReplyHistory.build(events))
                eligible.add(((Number) event.get("id")).longValue());
        }
        if (!eligible.containsAll(ids)) throw new CustomException("400", "Select valid official responses");
        if (mapper.touchVersion(id, version) != 1) conflict();
        String status = str(row.get("status"));
        for (Long target : ids) {
            logHistory(id, status, status, String.valueOf(target), req, "en",
                    publish ? "MAP_REPLY_PUBLISH" : "MAP_REPLY_HIDE");
        }
        phase5.audit(req, publish ? "MAP_REPLY_PUBLISH" : "MAP_REPLY_HIDE", "community_feedback", id,
                "Responses: " + ids.size());
    }

    @Transactional
    public void status(int id, Map<String, Object> body, HttpServletRequest req) {
        phase5.requireStaff(req);
        Map<String, Object> old = requireFeedback(id);
        int expectedVersion = requireCurrentVersion(old, body.get("version"));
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
        if (mapper.changeStatus(id, current, target, reply, expectedVersion, Phase5Service.id(req)) != 1) {
            conflict();
        }
        localeMapper.reply(id, lang(req));
        String action = "PENDING_APPROVAL".equals(target) ? "REQUEST_APPROVAL" :
                "PENDING_APPROVAL".equals(current) ? ("RESOLVED".equals(target) ? "APPROVE" : "REJECT") : "STATUS";
        int responseHistoryId = logHistory(id, current, target, reply, req, lang(req), action);
        if (Boolean.TRUE.equals(body.get("publishMapReply"))) {
            if (!"ADMIN".equals(role) || !"APPROVED".equals(old.get("publicationStatus"))
                    || mapMapper.sharingMap(id) == 0 || !"MAP_DETAILS_APPROVE".equals(mapMapper.detailState(id))) {
                throw new CustomException("403", "Map response publication requires an approved detailed pin and administrator access");
            }
            logHistory(id, target, target, String.valueOf(responseHistoryId), req, "en", "MAP_REPLY_PUBLISH");
        }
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
        if ("STAFF".equals(role) && !"PENDING_APPROVAL".equals(target)
                && "APPROVED".equals(old.get("publicationStatus"))
                && "MAP_DETAILS_APPROVE".equals(mapMapper.detailState(id))) {
            phase5.notifyAdministrators("Public response review", "Case #" + id + " has a staff response awaiting public review", id);
        }
        phase5.audit(req, "FEEDBACK_STATUS", "community_feedback", id, current + " -> " + target);
    }

    public Map<String, Object> stats(HttpServletRequest req) {
        phase5.requireStaff(req);
        return Map.of("totalFeedback", mapper.total(), "pendingFeedback", mapper.pending());
    }

    private void requireRole(HttpServletRequest req, String role, String message) {
        if (!role.equals(Phase5Service.role(req))) {
            throw new CustomException("403", message);
        }
    }

    private Map<String, Object> requireFeedback(int id) {
        Map<String, Object> row = mapper.byId(id);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        return row;
    }

    private Map<String, Object> requireOwnedFeedback(int id, HttpServletRequest req) {
        requireRole(req, "USER", "Community account required");
        Map<String, Object> row = requireFeedback(id);
        if (((Number) row.get("userId")).intValue() != Phase5Service.id(req)) {
            throw new CustomException("403", "Not your feedback");
        }
        return row;
    }

    private Integer constructionId(Object raw) {
        if (raw == null || str(raw).isBlank()) {
            return null;
        }
        Integer id;
        try {
            id = Integer.valueOf(str(raw));
        } catch (NumberFormatException e) {
            throw new CustomException("400", "Invalid construction ID");
        }
        if (construction.byId(id) == null) {
            throw new CustomException("400", "Construction item not found");
        }
        return id;
    }

    private String stationCode(Object raw, boolean sharePublic) {
        String code = MutiaraStations.normalize(str(raw));
        if (!code.isEmpty() && !MutiaraStations.valid(code)) {
            throw new CustomException("400", "Invalid station code");
        }
        if (code.isEmpty() && sharePublic) {
            throw new CustomException("400", "Choose a station before sharing station feedback");
        }
        return code;
    }

    private record Coordinates(BigDecimal latitude, BigDecimal longitude) {
    }

    private Coordinates coordinates(Object rawLat, Object rawLng, boolean showOnMap) {
        if (rawLat == null && rawLng == null) {
            if (showOnMap) {
                throw new CustomException("400", "Select a map location before publishing");
            }
            return null;
        }
        if (rawLat == null || rawLng == null) {
            throw new CustomException("400", "Both coordinates are required");
        }
        try {
            BigDecimal latitude = new BigDecimal(String.valueOf(rawLat));
            BigDecimal longitude = new BigDecimal(String.valueOf(rawLng));
            if (latitude.compareTo(BigDecimal.valueOf(-90)) < 0 || latitude.compareTo(BigDecimal.valueOf(90)) > 0 ||
                    longitude.compareTo(BigDecimal.valueOf(-180)) < 0 ||
                    longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
                throw new CustomException("400", "Invalid coordinates");
            }
            return new Coordinates(latitude, longitude);
        } catch (NumberFormatException e) {
            throw new CustomException("400", "Invalid coordinates");
        }
    }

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

    private int requireCurrentVersion(Map<String, Object> row, Object expected) {
        int expectedVersion = version(expected);
        if (((Number) row.get("version")).intValue() != expectedVersion) {
            conflict();
        }
        return expectedVersion;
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
        if (translations != null && Set.of("REPLY","STATUS","REQUEST_APPROVAL","APPROVE","REJECT").contains(action))
            translations.saved(id);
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
}
