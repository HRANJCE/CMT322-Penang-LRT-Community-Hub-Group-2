package com.example.controller;

import com.auth0.jwt.interfaces.DecodedJWT;
import com.example.common.Result;
import com.example.exception.CustomException;
import com.example.service.AuthSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth/session")
public class AuthSessionController {

    private final AuthSessionService sessions;

    public AuthSessionController(AuthSessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/status")
    public Result status(HttpServletRequest request) {
        DecodedJWT token = authenticatedToken(request);
        if (!sessions.isActive(token.getId(), token.getAudience().get(0), token.getExpiresAt().toInstant())) {
            throw new CustomException("401", "Invalid or expired session");
        }
        return Result.success();
    }

    @PostMapping("/activity")
    public Result activity(HttpServletRequest request) {
        DecodedJWT token = authenticatedToken(request);
        if (!sessions.touch(token.getId(), token.getAudience().get(0), token.getExpiresAt().toInstant())) {
            throw new CustomException("401", "Invalid or expired session");
        }
        return Result.success();
    }

    @PostMapping("/logout")
    public Result logout(HttpServletRequest request) {
        DecodedJWT token = authenticatedToken(request);
        sessions.revoke(token.getId(), token.getAudience().get(0), token.getExpiresAt().toInstant());
        return Result.success();
    }

    private DecodedJWT authenticatedToken(HttpServletRequest request) {
        if (!(request.getAttribute("authenticatedToken") instanceof DecodedJWT token)) {
            throw new CustomException("401", "Invalid or expired session");
        }
        return token;
    }
}
