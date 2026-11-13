package com.example.common.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

@Configuration
public class FeedbackUploadConfig {

    @Bean
    public MultipartConfigElement multipartConfigElement() {
        MultipartConfigFactory settings = new MultipartConfigFactory();
        settings.setMaxFileSize(DataSize.ofMegabytes(5));
        settings.setMaxRequestSize(DataSize.ofMegabytes(26));
        return settings.createMultipartConfig();
    }
}
