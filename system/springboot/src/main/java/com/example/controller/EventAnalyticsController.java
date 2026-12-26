package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.EventAnalyticsService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/lrt/events/analytics", "/lrt/events/management"})
public class EventAnalyticsController {

    @Resource
    private EventAnalyticsService analytics;

    @GetMapping("/overview")
    public Result overview(@RequestParam(defaultValue = "") String keyword,
                           @RequestParam(defaultValue = "") String status,
                           @RequestParam(defaultValue = "") String fromDate,
                           @RequestParam(defaultValue = "") String toDate,
                           @RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize,
                           HttpServletRequest request) {
        Object role = request.getAttribute("authenticatedRole");
        if (!("ADMIN".equals(role) || "STAFF".equals(role))
                || !(request.getAttribute("authenticatedId") instanceof Integer id) || id <= 0) {
            throw new CustomException("403", "Staff access required");
        }
        return Result.success(analytics.overview("ADMIN".equals(role), id, keyword, status,
                fromDate, toDate, pageNum, pageSize));
    }
}
