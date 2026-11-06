package com.example.common.config;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.example.common.Constants;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.service.AdminService;
import com.example.service.CommunityUserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.Map;
@Component
public class JWTInterceptor implements HandlerInterceptor {
    @Resource private AdminService adminService;
    @Resource private CommunityUserService communityUserService;
    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;
        String token = req.getHeader(Constants.TOKEN);
        if (token == null || token.isBlank()) throw new CustomException("401","Please sign in first");
        String role;String secret;
        try {
            String audience = JWT.decode(token).getAudience().get(0);
            String[] parts = audience.split("-");
            if(parts.length!=2) throw new IllegalArgumentException("Bad token");
            int id = Integer.parseInt(parts[0]); role=parts[1];
            if("ADMIN".equals(role)) {
                Admin admin = adminService.selectById(id);
                if(admin==null || admin.getPassword()==null) throw new IllegalArgumentException("Account missing");
                secret=admin.getPassword();
            } else if("USER".equals(role)) {
                Map<String,Object> user = communityUserService.findById(id);
                if(user==null || user.get("password")==null) throw new IllegalArgumentException("Account missing");
                secret=String.valueOf(user.get("password"));
            } else throw new IllegalArgumentException("Unknown role");
            JWTVerifier verifier=JWT.require(Algorithm.HMAC256(secret)).build();
            verifier.verify(token);
            // Route-level authorization, not just a client-side menu check.
            String path=req.getRequestURI();String method=req.getMethod();
            boolean adminRoute = path.startsWith("/admin/") || path.startsWith("/lrt/construction/admin") || path.startsWith("/lrt/feedback/admin")
                    || (path.startsWith("/notice/") && !"GET".equalsIgnoreCase(method)) || path.equals("/files/upload");
            if(adminRoute && !"ADMIN".equals(role)) throw new CustomException("403","Administrator permission required");
            req.setAttribute("authenticatedRole",role);
            req.setAttribute("authenticatedId",id);
            return true;
        } catch(CustomException e){throw e;}
          catch(JWTVerificationException | IllegalArgumentException | NullPointerException | IndexOutOfBoundsException e) {
              throw new CustomException("401","Invalid or expired session");
          }
    }
}
