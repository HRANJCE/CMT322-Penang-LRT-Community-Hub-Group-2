package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.mapper.Phase5Mapper;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
public class Phase5Controller {

    @Resource
    private Phase5Service service;

    @Resource
    private Phase5Mapper mapper;

    @GetMapping("/notifications")
    public Result inbox(HttpServletRequest request, @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(service.notifications(request, pageNum, pageSize));
    }

    @GetMapping("/notifications/unread")
    public Result unread(HttpServletRequest request) {
        return Result.success(Map.of("unread", mapper.unread(Phase5Service.role(request),
                Phase5Service.id(request))));
    }

    @PutMapping("/notifications/{id}/read")
    public Result read(@PathVariable long id, HttpServletRequest request) {
        if (mapper.markRead(id, Phase5Service.role(request), Phase5Service.id(request)) != 1) {
            throw new CustomException("404", "Notification not found");
        }
        return Result.success();
    }

    @PutMapping("/notifications/read-all")
    public Result readAll(HttpServletRequest request) {
        mapper.markAll(Phase5Service.role(request), Phase5Service.id(request));
        return Result.success();
    }

    @GetMapping("/admin/audit")
    public Result audits(HttpServletRequest request, @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        if (!"ADMIN".equals(Phase5Service.role(request))) {
            throw new CustomException("403", "Administrator permission required");
        }
        pageNum = Math.max(1, pageNum);
        pageSize = Math.max(1, Math.min(pageSize, 100));
        return Result.success(Map.of("records", mapper.audits(pageSize, (pageNum - 1) * pageSize),
                "total", mapper.auditCount(), "pageNum", pageNum, "pageSize", pageSize));
    }
}
