package com.example.common.config;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.example.common.Constants;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.service.AdminService;
import com.example.service.StaffService;
import com.example.service.CommunityUserService;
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

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            return true;
        }
        String token = req.getHeader(Constants.TOKEN);
        if (token == null || token.isBlank()) {
            throw new CustomException("401", "Please sign in first");
        }
        try {
            List<String> audience = JWT.decode(token).getAudience();
            if (audience == null || audience.isEmpty()) {
                throw new IllegalArgumentException("No audience");
            }
            String[] parts = audience.get(0).split("-");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Bad token");
            }
            int id = Integer.parseInt(parts[0]);
            String role = parts[1];
            String secret;
            if (Set.of("ADMIN", "STAFF").contains(role)) {
                Admin a = "STAFF".equals(role) ? staff.selectById(id) : admins.selectById(id);
                if (a == null || !role.equals(a.getRole()) || a.getPassword() == null) {
                    throw new IllegalArgumentException("Account missing");
                }
                secret = a.getPassword();
            } else if ("USER".equals(role)) {
                Map<String, Object> u = users.findById(id);
                if (u == null || !"USER".equals(u.get("role")) || u.get("password") == null) {
                    throw new IllegalArgumentException("Account missing");
                }
                secret = String.valueOf(u.get("password"));
            } else {
                throw new IllegalArgumentException("Invalid role");
            }
            JWTVerifier verifier = JWT.require(Algorithm.HMAC256(secret)).build();
            verifier.verify(token);
            String path = req.getRequestURI();
            String method = req.getMethod();
            boolean adminOnly = path.startsWith("/admin/") || path.startsWith("/staff/") ||
                    path.startsWith("/lrt/construction/admin") ||
                    (path.startsWith("/notice/") && !"GET".equalsIgnoreCase(method)) ||
                    path.equals("/files/upload");
            boolean teamRoute = path.startsWith("/lrt/feedback/admin/");
            if (adminOnly && !"ADMIN".equals(role)) {
                throw new CustomException("403", "Administrator permission required");
            }
            if (teamRoute && !Set.of("ADMIN", "STAFF").contains(role)) {
                throw new CustomException("403", "Staff access required");
            }
            req.setAttribute("authenticatedRole", role);
            req.setAttribute("authenticatedId", id);
            return true;
        } catch (CustomException e) {
            throw e;
        } catch (JWTVerificationException | IllegalArgumentException | NullPointerException | IndexOutOfBoundsException e) {
            throw new CustomException("401", "Invalid or expired session");
        }
    }
}
