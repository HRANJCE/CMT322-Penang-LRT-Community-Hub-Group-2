package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.EventLogisticsService;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/lrt/events")
public class EventLogisticsController {

    @Resource
    private EventLogisticsService logistics;

    @Resource
    private Phase5Service phase5;

    @GetMapping("/logistics/list")
    public Result events(@RequestParam(defaultValue = "") String keyword,
                         @RequestParam(defaultValue = "1") int pageNum,
                         @RequestParam(defaultValue = "10") int pageSize, HttpServletRequest request) {
        int id = requireTeam(request);
        return Result.success(logistics.events(isAdmin(request), id, keyword, pageNum, pageSize));
    }

    @GetMapping("/logistics/board/{eventId}")
    public Result board(@PathVariable int eventId, @RequestParam(defaultValue = "") String status,
                        @RequestParam(defaultValue = "1") int pageNum,
                        @RequestParam(defaultValue = "10") int pageSize, HttpServletRequest request) {
        int id = requireTeam(request);
        return Result.success(logistics.board(eventId, isAdmin(request), id, status, pageNum, pageSize));
    }

    @GetMapping("/admin/logistics/staff")
    public Result staffOptions(HttpServletRequest request) {
        requireAdmin(request);
        return Result.success(logistics.staffOptions());
    }

    @PostMapping("/admin/logistics/{eventId}/members/{staffId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result addMember(@PathVariable int eventId, @PathVariable int staffId,
                            @RequestBody Map<String, Object> body, HttpServletRequest request) {
        requireAdmin(request);
        logistics.addMember(eventId, staffId, body);
        phase5.audit(request, "EVENT_COMMITTEE_ADD", "community_event", eventId, "staffId=" + staffId);
        return Result.success();
    }

    @PutMapping("/admin/logistics/{eventId}/members/{staffId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result updateMember(@PathVariable int eventId, @PathVariable int staffId,
                               @RequestBody Map<String, Object> body, HttpServletRequest request) {
        requireAdmin(request);
        logistics.updateMember(eventId, staffId, body);
        phase5.audit(request, "EVENT_COMMITTEE_UPDATE", "community_event", eventId, "staffId=" + staffId);
        return Result.success();
    }

    @DeleteMapping("/admin/logistics/{eventId}/members/{staffId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result removeMember(@PathVariable int eventId, @PathVariable int staffId, HttpServletRequest request) {
        requireAdmin(request);
        logistics.removeMember(eventId, staffId);
        phase5.audit(request, "EVENT_COMMITTEE_REMOVE", "community_event", eventId, "staffId=" + staffId);
        return Result.success();
    }

    @PostMapping("/admin/logistics/{eventId}/tasks")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result addTask(@PathVariable int eventId, @RequestBody Map<String, Object> body,
                          HttpServletRequest request) {
        requireAdmin(request);
        int taskId = logistics.addTask(eventId, body);
        phase5.audit(request, "EVENT_TASK_CREATE", "event_task", taskId, "eventId=" + eventId);
        return Result.success();
    }

    @PutMapping("/admin/logistics/{eventId}/tasks/{taskId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result updateTask(@PathVariable int eventId, @PathVariable int taskId,
                             @RequestBody Map<String, Object> body, HttpServletRequest request) {
        requireAdmin(request);
        logistics.updateTask(eventId, taskId, body);
        phase5.audit(request, "EVENT_TASK_UPDATE", "event_task", taskId, "eventId=" + eventId);
        return Result.success();
    }

    @DeleteMapping("/admin/logistics/{eventId}/tasks/{taskId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result removeTask(@PathVariable int eventId, @PathVariable int taskId, HttpServletRequest request) {
        requireAdmin(request);
        logistics.removeTask(eventId, taskId);
        phase5.audit(request, "EVENT_TASK_REMOVE", "event_task", taskId, "eventId=" + eventId);
        return Result.success();
    }

    @PutMapping("/logistics/{eventId}/tasks/{taskId}/status")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result updateStatus(@PathVariable int eventId, @PathVariable int taskId,
                               @RequestBody Map<String, Object> body, HttpServletRequest request) {
        int id = requireTeam(request);
        logistics.updateStatus(eventId, taskId, isAdmin(request), id, body);
        phase5.audit(request, "EVENT_TASK_STATUS", "event_task", taskId,
                "eventId=" + eventId + ", status=" + body.get("status"));
        return Result.success();
    }

    private boolean isAdmin(HttpServletRequest request) {
        return "ADMIN".equals(request.getAttribute("authenticatedRole"));
    }

    private int requireTeam(HttpServletRequest request) {
        Object role = request.getAttribute("authenticatedRole");
        if (!("ADMIN".equals(role) || "STAFF".equals(role))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Staff access required");
        }
        return id;
    }

    private void requireAdmin(HttpServletRequest request) {
        if (!isAdmin(request) || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Administrator permission required");
        }
    }
}
