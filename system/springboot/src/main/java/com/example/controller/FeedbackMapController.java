package com.example.controller;

import com.example.common.Result;
import com.example.mapper.FeedbackMapMapper;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.example.exception.CustomException;
import java.util.Map;
import java.util.List;
import com.example.service.PublicMapReplyHistory;
import org.springframework.transaction.annotation.Transactional;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/lrt/map")
public class FeedbackMapController {

    @Resource
    private FeedbackMapMapper mapper;

    @GetMapping("/public/{id}")
    @Transactional(readOnly = true)
    public Result publicDetail(@PathVariable int id, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(details(id, false));
    }

    @GetMapping("/public/{id}/timeline")
    @Transactional(readOnly = true)
    public Result publicTimeline(@PathVariable int id, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(details(id, true));
    }

    private Map<String, Object> details(int id, boolean full) {
        Map<String, Object> detail = mapper.publicDetail(id);
        if (detail == null) throw new CustomException("404", "Public map details not found");
        List<Map<String, Object>> replies = PublicMapReplyHistory.build(mapper.publicReplyEvents(id));
        detail.put("imageIds", mapper.publicImageIds(id));
        detail.put("replyCount", replies.size());
        if (!replies.isEmpty()) {
            Map<String, Object> latest = replies.get(replies.size() - 1);
            detail.put("staffReply", latest.get("text"));
            detail.put("publishedAt", latest.get("createdAt"));
            detail.put("latestReplyRole", latest.get("role"));
        }
        if (full) detail.put("replies", replies);
        return detail;
    }

    // Public, non-sensitive build contract used to distinguish a stale backend
    // from an approved pin that simply has no consent for expanded details.
    @GetMapping("/public/version")
    public Result publicMapVersion(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(Map.of("revision", "lrt-public-map-v3"));
    }

    @GetMapping("/public")
    public Result listPublicPins(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(mapper.publicPins());
    }
}
