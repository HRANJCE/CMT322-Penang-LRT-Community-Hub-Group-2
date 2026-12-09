package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.Phase5Mapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class Phase5Service {

    @Resource
    private Phase5Mapper mapper;

    public static int id(HttpServletRequest request) {
        return (int)request.getAttribute("authenticatedId");
    }

    public static String role(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("authenticatedRole"));
    }

    public static boolean staff(HttpServletRequest request) {
        return Set.of("ADMIN", "STAFF").contains(role(request));
    }

    public void requireStaff(HttpServletRequest request) {
        if (!staff(request)) {
            throw new CustomException("403", "Staff access required");
        }
    }

    public void audit(HttpServletRequest request, String action, String type, Integer targetId, String details) {
        if (request.getAttribute("authenticatedId") == null) {
            return;
        }
        String ip = request.getRemoteAddr();
        mapper.audit(role(request), id(request), action, type, targetId,
                details == null ? null : details.substring(0, Math.min(500, details.length())), ip);
    }

    public void team(String title, String body, int feedbackId) {
        mapper.notifyTeam(title, body, "/manager/feedback?case=" + feedbackId);
    }

    public void notifyAdministrators(String title, String body, int feedbackId) {
        mapper.notifyAdmins(title, body, "/manager/feedback?case=" + feedbackId);
    }

    public void notifyAssignee(Integer assignee, String title, String body, int feedbackId) {
        if (assignee != null) {
            mapper.notifyStaff(assignee, title, body, "/manager/feedback?case=" + feedbackId);
        }
    }

    public void teamForCase(Integer assignee, String title, String body, int feedbackId) {
        notifyAdministrators(title, body, feedbackId);
        notifyAssignee(assignee, title, body, feedbackId);
    }

    public void resident(int userId, String title, String body, int feedbackId) {
        mapper.notifyOne("USER", userId, title, body, "/front/my-feedback?case=" + feedbackId);
    }

    public void attach(int feedbackId, int userId, Object attachments) {
        attachEvidence(feedbackId, userId, attachments, null);
    }

    public int attachEvidence(int feedbackId, int userId, Object attachments, Integer historyId) {
        if (attachments == null) {
            return 0;
        }
        if (!(attachments instanceof List<?> ids) || ids.size() > 5) {
            throw new CustomException("400", "Up to 5 images per case");
        }
        if (mapper.attachmentCount(feedbackId) + ids.size() > 15) {
            throw new CustomException("400", "A case can have up to 15 images in total");
        }
        Set<Integer> unique = new HashSet<>();
        for (Object v : ids) {
            int id;
            try {
                id = Integer.parseInt(String.valueOf(v));
            } catch (NumberFormatException e) {
                throw new CustomException("400", "Invalid attachment ID");
            }
            if (!unique.add(id) || mapper.attach(feedbackId, userId, id) != 1) {
                throw new CustomException("400", "Attachment is missing or not yours");
            }
            if (historyId != null && mapper.markAttachmentHistory(id, feedbackId, historyId) != 1) {
                throw new CustomException("500", "Unable to link evidence to case history");
            }
        }
        return unique.size();
    }

    public Map<String, Object> attachment(int id, HttpServletRequest request) {
        Map<String, Object> row = mapper.attachment(id);
        if (row == null) {
            throw new CustomException("404", "Attachment not found");
        }
        if (row.get("feedbackId") == null && !("USER".equals(role(request)) &&
                ((Number)row.get("userId")).intValue() == id(request))) {
            throw new CustomException("403", "Attachment not linked to a case");
        }
        if (!staff(request) && !("USER".equals(role(request)) &&
                ((Number)row.get("userId")).intValue() == id(request))) {
            throw new CustomException("403", "Not your attachment");
        }
        return row;
    }

    public List<Map<String, Object>> attachments(int feedbackId, HttpServletRequest request,
            com.example.mapper.FeedbackMapper feedback) {
        Map<String, Object> row = feedback.byId(feedbackId);
        if (row == null) {
            throw new CustomException("404", "Feedback not found");
        }
        if (!staff(request) && !("USER".equals(role(request)) &&
                ((Number)row.get("userId")).intValue() == id(request))) {
            throw new CustomException("403", "Not your feedback");
        }
        return mapper.attachments(feedbackId);
    }

    public Object notifications(HttpServletRequest req, int page, int size) {
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 50));
        return Map.of("records", mapper.inbox(role(req), id(req), size, (page - 1) * size),
                "unread", mapper.unread(role(req), id(req)), "pageNum", page);
    }

    public Phase5Mapper mapper() {
        return mapper;
    }
}
