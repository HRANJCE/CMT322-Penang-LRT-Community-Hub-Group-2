package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.CommunityEventService;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/lrt/events")
public class CommunityEventController {

    @Resource
    private CommunityEventService events;

    @Resource
    private Phase5Service phase5;

    @GetMapping("/public/list")
    public Result listPublic(@RequestParam(defaultValue = "") String keyword,
                             @RequestParam(defaultValue = "1") int pageNum,
                             @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(events.listPublic(keyword, pageNum, pageSize));
    }

    @GetMapping("/admin/list")
    public Result listAdmin(@RequestParam(defaultValue = "") String status,
                            @RequestParam(defaultValue = "") String keyword,
                            @RequestParam(defaultValue = "1") int pageNum,
                            @RequestParam(defaultValue = "10") int pageSize,
                            HttpServletRequest request) {
        requireAdmin(request);
        return Result.success(events.listAdmin(status, keyword, pageNum, pageSize));
    }

    @PostMapping("/admin/add")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result add(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        requireAdmin(request);
        int id = events.add(body);
        phase5.audit(request, "EVENT_CREATE", "community_event", id, null);
        return Result.success(Map.of("id", id, "registrationVersion", 3));
    }

    @PutMapping("/admin/update/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result update(@PathVariable int id, @RequestBody Map<String, Object> body,
                         HttpServletRequest request) {
        requireAdmin(request);
        events.update(id, body);
        phase5.audit(request, "EVENT_UPDATE", "community_event", id, null);
        return Result.success(Map.of("id", id, "registrationVersion", 3));
    }

    @DeleteMapping("/admin/delete/{id}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result delete(@PathVariable int id, HttpServletRequest request) {
        requireAdmin(request);
        events.delete(id);
        phase5.audit(request, "EVENT_DELETE", "community_event", id, null);
        return Result.success();
    }

    private void requireAdmin(HttpServletRequest request) {
        if (!"ADMIN".equals(request.getAttribute("authenticatedRole"))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Administrator permission required");
        }
    }
}
