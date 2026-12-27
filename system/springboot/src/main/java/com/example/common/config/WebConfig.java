package com.example.common.config;

import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Resource
    private JWTInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor).addPathPatterns("/**").excludePathPatterns("/",
                "/login", "/register", "/files/download/**", "/notice/selectAll", "/notice/selectPage",
                "/notice/selectById/**", "/lrt/translation/public", "/lrt/translation/public-pins",
                "/auth/password-reset/send-code", "/auth/password-reset/verify", "/auth/password-reset/confirm", "/lrt/construction/list",
                "/lrt/construction/detail/**", "/lrt/map/public", "/lrt/map/public/*", "/lrt/map/public/*/timeline", "/files/public-map/*/*",
                "/lrt/stations/public/**", "/lrt/events/public/list", "/lrt/events/public/translations", "/error");
    }
}
