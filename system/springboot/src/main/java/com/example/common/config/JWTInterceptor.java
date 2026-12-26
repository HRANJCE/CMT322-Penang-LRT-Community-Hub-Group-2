package com.example.common.config;

import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.example.common.Constants;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.service.AdminService;
import com.example.service.StaffService;
import com.example.service.CommunityUserService;
import com.example.utils.TokenUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.*;

@Component
public class JWTInterceptor implements HandlerInterceptor {

    @Resource
    private AdminService admins;

    @Resource
    private StaffService staff;

    @Resource
    private CommunityUserService users;

    @Resource
    private TokenUtils tokenUtils;

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            return true;
        }
        String token = req.getHeader(Constants.TOKEN);
        if (token == null || token.isBlank()) {
            throw new CustomException("401", "Please sign in first");
        }
        DecodedJWT verified;
        String identity;
        String role;
        int id;
        try {
            verified = tokenUtils.verifyToken(token);
            List<String> audience = verified.getAudience();
            if (audience == null || audience.size() != 1 || audience.get(0) == null) {
                throw new IllegalArgumentException("No audience");
            }
            identity = audience.get(0);
            String[] parts = identity.split("-", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Bad token");
            }
            id = Integer.parseInt(parts[0]);
            role = parts[1];
            if (id <= 0 || !Set.of("ADMIN", "STAFF", "USER").contains(role)) {
                throw new IllegalArgumentException("Invalid account identity");
            }
        } catch (JWTVerificationException | IllegalArgumentException e) {
            throw new CustomException("401", "Invalid or expired session");
        }

        // Account/database failures must reach the exception handler, not masquerade as expired JWTs.
        String passwordHash;
        Admin authenticatedAccount = null;
        if (Set.of("ADMIN", "STAFF").contains(role)) {
            Admin a = "STAFF".equals(role) ? staff.selectById(id) : admins.selectById(id);
            if (a == null || !role.equals(a.getRole()) || a.getPassword() == null) {
                throw new CustomException("401", "Invalid or expired session");
            }
            passwordHash = a.getPassword();
            authenticatedAccount = a;
        } else if ("USER".equals(role)) {
            Map<String, Object> u = users.findById(id);
            if (u == null || !"USER".equals(u.get("role")) || u.get("password") == null) {
                throw new CustomException("401", "Invalid or expired session");
            }
            passwordHash = String.valueOf(u.get("password"));
        } else {
            throw new CustomException("401", "Invalid or expired session");
        }
        if (!tokenUtils.matchesCredential(verified, identity, passwordHash)) {
            throw new CustomException("401", "Invalid or expired session");
        }
        String path = req.getRequestURI();
        String method = req.getMethod();
        boolean adminOnly = path.startsWith("/admin/") || path.startsWith("/staff/") ||
                path.startsWith("/lrt/construction/admin") ||
                path.startsWith("/lrt/events/admin/") ||
                (path.startsWith("/notice/") && !"GET".equalsIgnoreCase(method)) ||
                path.equals("/files/upload");
        boolean teamRoute = path.startsWith("/lrt/feedback/admin/")
                || path.startsWith("/lrt/events/logistics/")
                || path.startsWith("/lrt/events/analytics/")
                || path.startsWith("/lrt/events/management/");
        if (adminOnly && !"ADMIN".equals(role)) {
            throw new CustomException("403", "Administrator permission required");
        }
        if (teamRoute && !Set.of("ADMIN", "STAFF").contains(role)) {
            throw new CustomException("403", "Staff access required");
        }
        req.setAttribute("authenticatedToken", verified);
        req.setAttribute("authenticatedRole", role);
        req.setAttribute("authenticatedId", id);
        req.setAttribute("authenticatedAccount", authenticatedAccount);
        return true;
    }
}
