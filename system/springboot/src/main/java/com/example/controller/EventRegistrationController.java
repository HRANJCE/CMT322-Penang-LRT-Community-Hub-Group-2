package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.EventRegistrationService;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/lrt/events")
public class EventRegistrationController {

    @Resource
    private EventRegistrationService registrations;

    @Resource
    private Phase5Service phase5;

    @PostMapping("/registration/{eventId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result register(@PathVariable int eventId, HttpServletRequest request) {
        int userId = requireUser(request);
        registrations.register(eventId, userId);
        phase5.audit(request, "EVENT_REGISTER", "community_event", eventId, null);
        return Result.success();
    }

    @DeleteMapping("/registration/{eventId}")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result cancel(@PathVariable int eventId, HttpServletRequest request) {
        int userId = requireUser(request);
        registrations.cancel(eventId, userId);
        phase5.audit(request, "EVENT_UNREGISTER", "community_event", eventId, null);
        return Result.success();
    }

    @GetMapping("/registration/mine")
    public Result mine(@RequestParam(defaultValue = "1") int pageNum,
                       @RequestParam(defaultValue = "10") int pageSize, HttpServletRequest request) {
        return Result.success(registrations.mine(requireUser(request), pageNum, pageSize));
    }

    @GetMapping("/admin/registrations/{eventId}")
    public Result roster(@PathVariable int eventId, @RequestParam(defaultValue = "1") int pageNum,
                         @RequestParam(defaultValue = "10") int pageSize, HttpServletRequest request) {
        if (!"ADMIN".equals(request.getAttribute("authenticatedRole"))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Administrator permission required");
        }
        return Result.success(registrations.roster(eventId, pageNum, pageSize));
    }

    private int requireUser(HttpServletRequest request) {
        if (!"USER".equals(request.getAttribute("authenticatedRole"))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Community account required");
        }
        return id;
    }
}
