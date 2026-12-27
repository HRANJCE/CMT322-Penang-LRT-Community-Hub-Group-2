package com.example.controller;

import com.example.common.Result;
import com.example.service.FeedbackService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/lrt/feedback")
public class FeedbackController {

    @Resource
    private FeedbackService feedback;

    @PostMapping("/submit")
    public Result submit(@RequestBody Map<String, Object> input, HttpServletRequest request) {
        return Result.success(Map.of("id", feedback.submit(input, request)));
    }

    @GetMapping("/mine")
    public Result mine(HttpServletRequest req) {
        return Result.success(feedback.mine(req));
    }

    @GetMapping("/admin/list")
    public Result all(HttpServletRequest req, @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize, @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String category, @RequestParam(defaultValue = "") String keyword) {
        return Result.success(feedback.all(req, pageNum, pageSize, status, category, keyword));
    }

    @GetMapping("/history/{id}")
    public Result history(@PathVariable int id, HttpServletRequest req) {
        return Result.success(feedback.history(id, req));
    }

    @GetMapping("/{id}/attachments")
    public Result attachments(@PathVariable int id, HttpServletRequest req) {
        return Result.success(feedback.attachments(id, req));
    }

    @PutMapping("/reply/{id}")
    public Result residentReply(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        feedback.residentReply(id, body, req);
        return Result.success();
    }

    @PutMapping("/confirm/{id}")
    public Result residentConfirm(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        feedback.residentConfirm(id, body, req);
        return Result.success();
    }

    @GetMapping("/admin/staff")
    public Result staffList(HttpServletRequest req) {
        return Result.success(feedback.staffList(req));
    }

    @PutMapping("/admin/claim/{id}")
    public Result claim(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.claim(id, body, req);
        return Result.success();
    }

    @PutMapping("/admin/assign/{id}")
    public Result assign(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.assign(id, body, req);
        return Result.success();
    }

    @PutMapping("/admin/publication/{id}")
    public Result publication(@PathVariable int id, @RequestBody Map<String, Object> body,
            HttpServletRequest req) {
        feedback.publication(id, body, req);
        return Result.success();
    }

    @PutMapping("/map-details/{id}")
    public Result requestMapDetails(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.requestMapDetails(id, body, req);
        return Result.success();
    }

    @PutMapping("/admin/map-details/{id}")
    public Result approveMapDetails(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.approveMapDetails(id, body, req);
        return Result.success();
    }

    @PutMapping("/admin/map-replies/{id}")
    public Result publishMapReplies(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.publishMapReplies(id, body, req);
        return Result.success();
    }

    @PutMapping("/admin/status/{id}")
    public Result status(@PathVariable int id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        feedback.status(id, body, req);
        return Result.success();
    }

    @GetMapping("/admin/stats")
    public Result stats(HttpServletRequest req) {
        return Result.success(feedback.stats(req));
    }
}
