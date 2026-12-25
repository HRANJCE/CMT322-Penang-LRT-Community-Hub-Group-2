package com.example.controller;

import com.example.common.Result;
import com.example.entity.Account;
import com.example.service.AdminService;
import com.example.service.LoginAttemptService;
import com.example.service.StaffService;
import com.example.service.CommunityUserService;
import com.example.service.PasswordResetService;
import com.example.service.Phase5Service;
import com.example.exception.CustomException;
import com.example.entity.Admin;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;

@RestController
public class WebController {

    @Resource
    private AdminService adminService;

    @Resource
    private StaffService staffService;

    @Resource
    private CommunityUserService communityUserService;

    @Resource
    private PasswordResetService reset;

    @Resource
    private Phase5Service phase5;

    @Resource
    private LoginAttemptService loginAttemptService;

    @GetMapping("/")
    public Result hello() {
        return Result.success("LRT Community Hub API");
    }

    @PostMapping("/login")
    public Result login(@RequestBody Account account, HttpServletRequest request) {
        String role = account.getRole() == null ? "" : account.getRole();
        if (!Set.of("ADMIN", "STAFF", "USER").contains(role)) {
            return Result.error("400", "Choose an account role");
        }
        return loginAttemptService.authenticate(account.getUsername(), request.getRemoteAddr(),
                () -> authenticate(account));
    }

    private Result authenticate(Account account) {
        if (Set.of("ADMIN", "STAFF").contains(account.getRole())) {
            Admin admin = "STAFF".equals(account.getRole()) ?
                    staffService.login(account) : adminService.login(account);
            if (!account.getRole().equals(admin.getRole())) {
                throw new CustomException("401", "Incorrect account type");
            }
            Map<String, Object> safe = new LinkedHashMap<>();
            safe.put("id", admin.getId());
            safe.put("username", admin.getUsername());
            safe.put("name", admin.getName());
            safe.put("role", admin.getRole());
            safe.put("avatar", admin.getAvatar());
            safe.put("token", admin.getToken());
            return Result.success(safe);
        }
        if ("USER".equals(account.getRole())) {
            return Result.success(communityUserService.login(account.getUsername(), account.getPassword()));
        }
        return Result.error("400", "Choose an account role");
    }

    @PostMapping("/register")
    public Result register(@RequestBody Map<String, Object> input) {
        communityUserService.register(input);
        return Result.success();
    }

    @GetMapping("/account/profile")
    public Result profile(HttpServletRequest req) {
        String role = Phase5Service.role(req);
        int id = Phase5Service.id(req);
        if ("USER".equals(role)) {
            return Result.success(communityUserService.publicProfile(id));
        }
        Admin row = "STAFF".equals(role) ? staffService.selectById(id) : adminService.selectById(id);
        if (row == null) {
            throw new CustomException("404", "Account not found");
        }
        row.setPassword(null);
        return Result.success(row);
    }

    @PutMapping("/account/profile")
    public Result profileUpdate(@RequestBody Map<String, Object> body, HttpServletRequest req) {
        String role = Phase5Service.role(req);
        int id = Phase5Service.id(req);
        if ("USER".equals(role)) {
            Map<String, Object> data = communityUserService.updateProfile(id, body);
            phase5.audit(req, "PROFILE_UPDATE", "community_user", id, null);
            return Result.success(data);
        }
        Admin row = new Admin();
        row.setId(id);
        row.setName(CommunityUserService.str(body.get("name")));
        row.setPhone(CommunityUserService.str(body.get("phone")));
        row.setEmail(CommunityUserService.str(body.get("email")));
        row.setAvatar(CommunityUserService.str(body.get("avatar")));
        if (row.getName().isBlank() || row.getName().length() > 80 || row.getPhone().length() > 32 ||
                row.getEmail().length() > 120 || (!row.getEmail().isBlank() &&
                !row.getEmail().matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$"))) {
            throw new CustomException("400", "Invalid profile");
        }
        if ("STAFF".equals(role)) {
            staffService.updateById(row);
        } else {
            adminService.updateById(row);
        }
        phase5.audit(req, "PROFILE_UPDATE", "STAFF".equals(role) ? "staff" : "admin", id, null);
        Admin saved = "STAFF".equals(role) ? staffService.selectById(id) : adminService.selectById(id);
        saved.setPassword(null);
        return Result.success(saved);
    }

    @PutMapping("/updatePassword")
    public Result updatePassword(@RequestBody
    Account account, HttpServletRequest request) {
        String role = Phase5Service.role(request);
        int id = Phase5Service.id(request);
        if ("USER".equals(role)) communityUserService.changePassword(id, account.getPassword(),
                account.getNewPassword()); else if (Set.of("ADMIN", "STAFF").contains(role)) {
            Admin me = "STAFF".equals(role) ? staffService.selectById(id) : adminService.selectById(id);
            if (me == null) {
                throw new CustomException("404", "Account not found");
            }
            account.setUsername(me.getUsername());
            account.setRole(role);
            if ("STAFF".equals(role)) {
                staffService.updatePassword(account);
            } else {
                adminService.updatePassword(account);
            }
        } else {
            throw new CustomException("403", "Unsupported role");
        }
        phase5.audit(request, "PASSWORD_CHANGE", role.equals("USER") ? "community_user" : ("STAFF".equals(role) ? "staff" : "admin"), id, null);
        return Result.success();
    }

    @PostMapping("/auth/password-reset/send-code")
    public Result resetSendCode(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return Result.success(reset.sendCode(body, request.getRemoteAddr()));
    }

    @PostMapping("/auth/password-reset/verify")
    public Result resetVerify(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return Result.success(Map.of("resetToken", reset.verify(body, request.getRemoteAddr()),
                "expiresInSeconds", 300));
    }

    @PostMapping("/auth/password-reset/confirm")
    public Result resetConfirm(@RequestBody Map<String, Object> body) {
        reset.confirm(body);
        return Result.success();
    }
}
