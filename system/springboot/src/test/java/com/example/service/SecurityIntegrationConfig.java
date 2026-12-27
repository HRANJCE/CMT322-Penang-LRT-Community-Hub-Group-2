package com.example.service;

import com.example.common.config.CorsConfig;
import com.example.common.config.JWTInterceptor;
import com.example.common.config.JwtConfig;
import com.example.common.config.WebConfig;
import com.example.controller.*;
import com.example.exception.GlobalExceptionHandler;
import com.example.mapper.*;
import com.example.utils.TokenUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.mockito.Mockito.mock;

@TestConfiguration(proxyBeanMethods = false)
@EnableWebMvc
@Import({
        WebConfig.class, JWTInterceptor.class, TokenUtils.class, GlobalExceptionHandler.class,
        WebController.class, AuthSessionController.class, AdminController.class, StaffController.class,
        Phase5Controller.class, FeedbackController.class, FileController.class,
        IndexFeedbackTranslationController.class, CommunityEventController.class,
        EventRegistrationController.class, EventLogisticsController.class, EventAttendanceController.class,
        EventAnalyticsController.class, EventAnalyticsExportController.class,
        AdminService.class, StaffService.class, CommunityUserService.class,
        AccountUsernameService.class, PasswordResetService.class, PasswordResetChallengeStore.class, LoginAttemptService.class,
        Phase5Service.class, FeedbackService.class, PrivateFeedbackTranslationService.class, CommunityEventService.class,
        EventTranslationService.class,
        EventRegistrationService.class, EventLogisticsService.class, EventAttendanceService.class,
        EventAnalyticsService.class, EventAnalyticsExportService.class
})
class SecurityIntegrationConfig {

    static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Bean
    JwtConfig jwtConfig() throws IOException {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        // A fresh test key overrides the file path; no local credential file is used.
        return new JwtConfig(Base64.getEncoder().encodeToString(key), "unused-test-key");
    }

    @Bean
    TestClock testClock() {
        return new TestClock();
    }

    @Bean
    AuthSessionService authSessionService(TestClock clock) {
        return new AuthSessionService(clock, 1000, 30);
    }

    @Bean
    CorsFilter corsFilter() {
        return new CorsConfig(ALLOWED_ORIGIN + ",http://127.0.0.1:5173").corsFilter();
    }

    @Bean
    IndexTranslationCacheMapper indexTranslationCacheMapper() { return mock(IndexTranslationCacheMapper.class); }

    @Bean
    IndexTranslateService translator() {
        return mock(IndexTranslateService.class);
    }

    // Persistence and the external translator are mocked. MVC, security and other services are real.
    @Bean
    AdminMapper adminMapper() {
        return mock(AdminMapper.class);
    }

    @Bean
    StaffMapper staffMapper() {
        return mock(StaffMapper.class);
    }

    @Bean
    CommunityUserMapper communityUserMapper() {
        return mock(CommunityUserMapper.class);
    }

    @Bean
    AccountUsernameMapper accountUsernameMapper() {
        return mock(AccountUsernameMapper.class);
    }

    @Bean
    VerificationMailService verificationMailService() {
        return mock(VerificationMailService.class);
    }

    @Bean
    Phase5Mapper phase5Mapper() {
        return mock(Phase5Mapper.class);
    }

    @Bean
    FeedbackMapper feedbackMapper() {
        return mock(FeedbackMapper.class);
    }

    @Bean
    FeedbackTranslationMapper feedbackTranslationMapper() { return mock(FeedbackTranslationMapper.class); }

    @Bean
    FeedbackLocaleMapper feedbackLocaleMapper() {
        return mock(FeedbackLocaleMapper.class);
    }

    @Bean
    FeedbackMapMapper feedbackMapMapper() {
        return mock(FeedbackMapMapper.class);
    }

    @Bean
    ConstructionMapper constructionMapper() {
        return mock(ConstructionMapper.class);
    }

    @Bean
    StationFeedbackMapper stationFeedbackMapper() {
        return mock(StationFeedbackMapper.class);
    }

    @Bean
    EventTranslationMapper eventTranslationMapper() { return mock(EventTranslationMapper.class); }

    @Bean
    CommunityEventMapper communityEventMapper() {
        return mock(CommunityEventMapper.class);
    }

    @Bean
    EventAttendanceMapper eventAttendanceMapper() {
        return mock(EventAttendanceMapper.class);
    }

    @Bean
    EventRegistrationMapper eventRegistrationMapper() {
        return mock(EventRegistrationMapper.class);
    }

    @Bean
    EventLogisticsMapper eventLogisticsMapper() {
        return mock(EventLogisticsMapper.class);
    }

    @Bean
    EventAnalyticsMapper eventAnalyticsMapper() {
        return mock(EventAnalyticsMapper.class);
    }

    static final class TestClock extends Clock {
        private Instant now = Instant.now();

        void advance(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
