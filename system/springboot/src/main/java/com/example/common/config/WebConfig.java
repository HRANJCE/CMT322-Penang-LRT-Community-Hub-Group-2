package com.example.common.config;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
@Configuration
public class WebConfig implements WebMvcConfigurer {
 @Resource private JWTInterceptor jwtInterceptor;
 @Override public void addInterceptors(InterceptorRegistry registry) {
  registry.addInterceptor(jwtInterceptor).addPathPatterns("/**")
   .excludePathPatterns("/", "/login", "/register", "/files/download/**",
    "/notice/selectAll", "/notice/selectPage", "/notice/selectById/**",
    "/desktop/shutdown", "/front/**", "/manager/**", "/assets/**", "/favicon.ico", "/404", "/index.html", "/lrt/construction/list", "/lrt/construction/detail/**", "/lrt/map/public", "/error");
 }
}
