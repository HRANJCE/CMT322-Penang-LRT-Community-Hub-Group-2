package com.example.controller;

import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.EventAttendanceService;
import com.example.service.Phase5Service;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/lrt/events/attendance")
public class EventAttendanceController {
    @Resource private EventAttendanceService attendance;
    @Resource private Phase5Service phase5;

    @PostMapping("/pass/{eventId}")
    public Result pass(@PathVariable int eventId,HttpServletRequest request,HttpServletResponse response) {
        if (!"USER".equals(role(request))) throw new CustomException("403","Community account required");
        response.setHeader("Cache-Control","no-store");
        return Result.success(attendance.issue(eventId,id(request)));
    }

    @GetMapping("/events")
    public Result events(@RequestParam(defaultValue="") String keyword,
                         @RequestParam(defaultValue="1") int pageNum,@RequestParam(defaultValue="10") int pageSize,
                         HttpServletRequest request) {
        return Result.success(attendance.listing(role(request),id(request),keyword,pageNum,pageSize));
    }

    @GetMapping("/roster/{eventId}")
    public Result roster(@PathVariable int eventId,@RequestParam(defaultValue="1") int pageNum,
                         @RequestParam(defaultValue="10") int pageSize,HttpServletRequest request,
                         HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        return Result.success(attendance.roster(eventId,role(request),id(request),pageNum,pageSize));
    }

    @PostMapping("/check-in/{eventId}")
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Result scan(@PathVariable int eventId,@RequestBody Map<String,Object> body,HttpServletRequest request) {
        Map<String,Object> receipt = attendance.scan(eventId,
                body.get("passCode") instanceof String code ? code : null,role(request),id(request));
        if (Boolean.FALSE.equals(receipt.get("alreadyCheckedIn")))
            phase5.audit(request,"EVENT_CHECK_IN","community_event",eventId,"registrationId="+receipt.get("registrationId"));
        return Result.success(receipt);
    }
    private String role(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("authenticatedRole"));
    }
    private int id(HttpServletRequest request) {
        if (!(request.getAttribute("authenticatedId") instanceof Integer id) || id<=0)
            throw new CustomException("401","Please log in");
        return id;
    }
}
