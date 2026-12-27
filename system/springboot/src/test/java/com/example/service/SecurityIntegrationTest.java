package com.example.service;

import com.auth0.jwt.JWT;
import com.example.common.Constants;
import com.example.common.config.JwtConfig;
import com.example.controller.FileController;
import com.example.entity.Admin;
import com.example.mapper.*;
import com.example.utils.TokenUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.filter.CorsFilter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityIntegrationTest {

    private static final String PASSWORD = "test-password-123";
    private static final String ORIGIN = SecurityIntegrationConfig.ALLOWED_ORIGIN;

    @TempDir
    Path storage;

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private TokenUtils tokens;
    private SecurityIntegrationConfig.TestClock clock;
    private CommunityUserMapper users;
    private AdminMapper admins;
    private StaffMapper staff;
    private AccountUsernameMapper usernames;
    private VerificationMailService mail;
    private FeedbackMapper feedback;
    private Phase5Mapper phase5;
    private CommunityEventMapper events;
    private EventRegistrationMapper registrations;
    private EventAttendanceMapper attendance;
    private EventLogisticsMapper logistics;
    private EventAnalyticsMapper analytics;
    private String userHash;
    private String adminHash;
    private String staffHash;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                "translation-test", Map.of("index-translate.event-auto-enabled", "false")));
        context.register(SecurityIntegrationConfig.class);
        context.refresh();

        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean(CorsFilter.class))
                .build();

        FileController files = context.getBean(FileController.class);
        ReflectionTestUtils.setField(files, "configuredStorageDir", storage.toAbsolutePath().toString());

        tokens = context.getBean(TokenUtils.class);
        clock = context.getBean(SecurityIntegrationConfig.TestClock.class);
        users = context.getBean(CommunityUserMapper.class);
        admins = context.getBean(AdminMapper.class);
        staff = context.getBean(StaffMapper.class);
        usernames = context.getBean(AccountUsernameMapper.class);
        mail = context.getBean(VerificationMailService.class);
        feedback = context.getBean(FeedbackMapper.class);
        phase5 = context.getBean(Phase5Mapper.class);
        events = context.getBean(CommunityEventMapper.class);
        registrations = context.getBean(EventRegistrationMapper.class);
        attendance = context.getBean(EventAttendanceMapper.class);
        when(attendance.schemaColumns()).thenReturn(6);
        logistics = context.getBean(EventLogisticsMapper.class);
        analytics = context.getBean(EventAnalyticsMapper.class);

        userHash = encoder.encode(PASSWORD);
        adminHash = encoder.encode(PASSWORD);
        staffHash = encoder.encode(PASSWORD);
        when(users.findById(7)).thenAnswer(call -> resident(7, userHash));
        when(users.findById(8)).thenAnswer(call -> resident(8, userHash));
        when(users.findByUsername("member7")).thenAnswer(call -> resident(7, userHash));
        when(admins.selectById(2)).thenAnswer(call -> managed(2, "ADMIN", adminHash));
        when(admins.selectByUsername("admin2")).thenAnswer(call -> managed(2, "ADMIN", adminHash));
        when(staff.selectById(4)).thenAnswer(call -> managed(4, "STAFF", staffHash));
        when(staff.selectByUsername("staff4")).thenAnswer(call -> managed(4, "STAFF", staffHash));
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void publicEventListIsAccessibleButNeverRequestsDrafts() throws Exception {
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        expectCode(get("/lrt/events/public/list").param("status", "DRAFT"), "200");
        verify(events).count("PUBLISHED", "");
        verify(events).list("PUBLISHED", "", 10, 0L);
    }

    @Test
    void protectedRoutesRejectMissingAndInvalidTokens() throws Exception {
        for (String path : List.of("/account/profile", "/admin/selectAll",
                "/lrt/feedback/mine", "/lrt/events/registration/mine",
                "/lrt/events/analytics/overview", "/auth/session/status")) {
            expectCode(get(path), "401");
            expectCode(get(path).header(Constants.TOKEN, "invalid-token"), "401");
        }
        verifyNoInteractions(users, admins, staff, feedback, registrations, analytics);
    }

    @Test
    void realLoginWorksForEveryRoleWithoutExposingPasswords() throws Exception {
        String member = login("member7", "USER");
        String manager = login("admin2", "ADMIN");
        String worker = login("staff4", "STAFF");

        assertNotEquals(member, manager);
        assertNotEquals(manager, worker);
        assertEquals("7-USER", JWT.decode(member).getAudience().get(0));
        assertEquals("2-ADMIN", JWT.decode(manager).getAudience().get(0));
        assertEquals("4-STAFF", JWT.decode(worker).getAudience().get(0));

        expectCode(auth(get("/account/profile"), member), "200")
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        expectCode(auth(get("/account/profile"), manager), "200")
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        expectCode(auth(get("/account/profile"), worker), "200")
                .andExpect(jsonPath("$.data.role").value("STAFF"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void tamperedJwtIsRejectedBeforeAccountLookup() throws Exception {
        String[] parts = userToken().split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        String invalid = parts[0] + "." + parts[1] + "." + replacement + parts[2].substring(1);
        expectCode(auth(get("/account/profile"), invalid), "401");
        verifyNoInteractions(users, admins, staff);
    }

    @Test
    void expiredAndUnregisteredSignedTokensCannotAuthenticate() throws Exception {
        JwtConfig config = context.getBean(JwtConfig.class);
        String version = config.credentialVersion("7-USER", userHash);
        String expired = JWT.create().withJWTId("expired-test").withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, version)
                .withExpiresAt(Date.from(Instant.now().minusSeconds(60)))
                .sign(config.getAlgorithm());
        String unregistered = JWT.create().withJWTId("unregistered-test").withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, version)
                .withExpiresAt(Date.from(Instant.now().plusSeconds(60)))
                .sign(config.getAlgorithm());

        expectCode(auth(get("/account/profile"), expired), "401");
        expectCode(auth(get("/account/profile"), unregistered), "401");
        verifyNoInteractions(users, admins, staff);
    }

    @Test
    void logoutRevokesOnlyTheCurrentSession() throws Exception {
        String first = userToken();
        String second = userToken();

        expectCode(auth(post("/auth/session/logout"), first), "200");
        expectCode(auth(get("/auth/session/status"), first), "401");
        expectCode(auth(post("/auth/session/activity"), first), "401");
        expectCode(auth(get("/auth/session/status"), second), "200");
    }

    @Test
    void activityExtendsIdleSessionAndExpiredSessionCannotBeRevived() throws Exception {
        String token = userToken();
        clock.advance(20);
        expectCode(auth(post("/auth/session/activity"), token), "200");
        clock.advance(20);
        expectCode(auth(get("/auth/session/status"), token), "200");
        clock.advance(10);
        expectCode(auth(get("/auth/session/status"), token), "401");
        expectCode(auth(post("/auth/session/activity"), token), "401");
    }

    @Test
    void passwordChangeInvalidatesEarlierTokens() throws Exception {
        doAnswer(call -> {
            userHash = call.getArgument(1);
            return 1;
        }).when(users).setPassword(eq(7), anyString());
        String token = userToken();
        String newPassword = "new-test-password";

        expectCode(auth(body(put("/updatePassword"), Map.of(
                "id", 8, "role", "ADMIN", "password", PASSWORD, "newPassword", newPassword)), token), "200");
        assertTrue(encoder.matches(newPassword, userHash));
        verify(users).setPassword(eq(7), anyString());
        verify(users, never()).setPassword(eq(8), anyString());
        expectCode(auth(get("/account/profile"), token), "401");

        expectCode(body(post("/login"), Map.of("username", "member7", "role", "USER",
                "password", newPassword)), "200").andExpect(jsonPath("$.data.token").isString());
    }

    @Test
    void repeatedFailedLoginsAreBlockedBeforeAccountLookup() throws Exception {
        for (int i = 0; i < 5; i++) {
            expectCode(body(post("/login"), Map.of("username", "missing_member",
                    "role", "USER", "password", PASSWORD)), "401");
        }
        expectCode(body(post("/login"), Map.of("username", "MISSING_MEMBER",
                "role", "USER", "password", PASSWORD)), "429");

        verify(users, times(5)).findByUsername("missing_member");
        verify(users, never()).findByUsername("MISSING_MEMBER");
    }

    @Test
    void crossOriginRequestsUseTheRealAllowlist() throws Exception {
        mvc.perform(options("/account/profile")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "token,x-language"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));

        mvc.perform(auth(get("/account/profile"), userToken())
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        verifyNoInteractions(users);

        expectCode(auth(get("/account/profile"), userToken()).header(HttpHeaders.ORIGIN, ORIGIN), "200")
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));
    }

    @Test
    void adminEndpointsRejectStaffAndCommunityAccounts() throws Exception {
        for (String token : List.of(userToken(), staffToken())) {
            for (String path : List.of("/admin/selectAll", "/staff/selectAll", "/admin/audit",
                    "/lrt/events/admin/list", "/lrt/events/admin/registrations/5")) {
                expectCode(auth(get(path), token), "403");
            }
        }
        verify(admins, never()).selectAll(any(Admin.class));
        verify(staff, never()).selectAll(any(Admin.class));
        verifyNoInteractions(events, registrations, phase5);

        when(admins.selectAll(any(Admin.class))).thenReturn(List.of(managed(2, "ADMIN", adminHash)));
        expectCode(auth(get("/admin/selectAll"), adminToken()), "200")
                .andExpect(jsonPath("$.data[0].role").value("ADMIN"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist());
    }

    @Test
    void communityAccountCannotBecomeAdminThroughRegistrationPayload() throws Exception {
        when(users.create(anyMap())).thenAnswer(call -> {
            Map<String, Object> row = call.getArgument(0);
            assertFalse(row.containsKey("id"));
            assertFalse(row.containsKey("role"));
            assertTrue(encoder.matches(PASSWORD, (String) row.get("password")));
            row.put("id", 9);
            return 1;
        });

        expectCode(body(post("/register"), Map.of("id", 2, "role", "ADMIN",
                "username", "new_member", "name", "Resident", "password", PASSWORD,
                "email", "member@example.test", "phone", "60123456789")), "200");

        verify(usernames).insert("new_member", "COMMUNITY_USER", 9);
        verifyNoInteractions(admins, staff);
    }

    @Test
    void profileUpdateUsesAuthenticatedAccountNotSubmittedId() throws Exception {
        expectCode(auth(body(put("/account/profile"), Map.of("id", 8, "role", "ADMIN",
                "name", "Updated name", "phone", "60123456789",
                "email", "member@example.test")), userToken()), "200");
        verify(users).updateProfile(7, "Updated name", "60123456789", "member@example.test", null);
        verify(users, never()).updateProfile(eq(8), anyString(), any(), any(), any());
        verifyNoInteractions(admins, staff);
    }

    @Test
    void anotherResidentsFeedbackAndTranslationArePrivate() throws Exception {
        when(feedback.byId(42)).thenReturn(Map.of("userId", 7, "status", "RESOLVED", "version", 2));
        when(feedback.translationSource(42)).thenReturn(Map.of("userId", 7, "title", "Private case"));
        when(feedback.history(42)).thenReturn(List.of(Map.of("id", 81, "note", "Owned case")));

        String stranger = tokens.createToken("8-USER", userHash);
        expectCode(auth(get("/lrt/feedback/history/42"), stranger), "403");
        expectCode(auth(get("/lrt/feedback/42/attachments"), stranger), "403");
        expectCode(auth(get("/lrt/translation/feedback").param("ids", "42").param("locale", "zh"),
                stranger), "403");
        expectCode(auth(body(put("/lrt/feedback/reply/42"), Map.of("version", 2, "reply", "Other")),
                stranger), "403");
        expectCode(auth(body(put("/lrt/feedback/confirm/42"), Map.of("version", 2)), stranger), "403");

        verify(feedback, never()).history(42);
        verify(feedback, never()).residentUpdate(anyInt(), anyString(), anyString(), anyInt());
        verifyNoInteractions(phase5);

        expectCode(auth(get("/lrt/feedback/history/42"), userToken()), "200")
                .andExpect(jsonPath("$.data[0].note").value("Owned case"));
        expectCode(auth(get("/lrt/translation/feedback").param("ids", "42").param("locale", "zh"),
                userToken()), "200").andExpect(jsonPath("$.data['42'].fieldStates.title").value("PENDING"));
    }

    @Test
    void staffCannotApproveCasesOrModifyAnotherStaffMembersCase() throws Exception {
        when(feedback.byId(42)).thenReturn(Map.of("userId", 7, "status", "PENDING_APPROVAL",
                "version", 3, "assignedStaffId", 4));
        expectCode(auth(body(put("/lrt/feedback/admin/status/42"), Map.of(
                "status", "RESOLVED", "reply", "Approved", "version", 3)), staffToken()), "403");

        when(feedback.byId(42)).thenReturn(Map.of("userId", 7, "status", "IN_PROGRESS",
                "version", 3, "assignedStaffId", 5));
        expectCode(auth(body(put("/lrt/feedback/admin/status/42"), Map.of(
                "status", "PENDING_APPROVAL", "reply", "Checked", "version", 3)), staffToken()), "403");

        verify(feedback, never()).changeStatus(anyInt(), anyString(), anyString(), anyString(), anyInt(), anyInt());
        verifyNoInteractions(phase5);
    }

    @Test
    void privateImagesCannotBeReadThroughPublicDownloadOrAnotherUser() throws Exception {
        byte[] image = tinyPng();
        String filename = "private-test.png";
        Files.write(storage.resolve(filename), image);
        when(phase5.privateFilenameExists(filename)).thenReturn(1);
        when(phase5.attachment(11)).thenReturn(Map.of("userId", 7, "feedbackId", 42,
                "fileName", filename, "mimeType", "image/png"));

        expectCode(get("/files/download/" + filename), "403");
        expectCode(get("/files/feedback/11"), "401");
        expectCode(auth(get("/files/feedback/11"), tokens.createToken("8-USER", userHash)), "403");

        mvc.perform(auth(get("/files/feedback/11"), userToken()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(content().bytes(image));
    }

    @Test
    void uploadRejectsNonImageContentAndWrongRoleBeforeStorage() throws Exception {
        MockMultipartFile fake = new MockMultipartFile("file", "fake.png", "image/png",
                "This is not image data.".getBytes(StandardCharsets.UTF_8));
        expectCode(auth(multipart("/files/upload/feedback").file(fake), userToken()), "400");
        MockMultipartFile real = new MockMultipartFile("file", "test.png", "image/png", tinyPng());
        expectCode(auth(multipart("/files/upload/feedback").file(real), staffToken()), "403");
        expectCode(multipart("/files/upload/avatar").file(real), "401");

        try (var contents = Files.list(storage)) {
            assertEquals(0, contents.count());
        }
        verifyNoInteractions(phase5);
    }

    @Test
    void notificationsAndRegistrationHistoryUseAuthenticatedUserId() throws Exception {
        String token = userToken();
        expectCode(auth(put("/notifications/81/read").param("userId", "8"), token), "404");
        verify(phase5).markRead(81L, "USER", 7);
        when(events.registrationSchemaColumnCount()).thenReturn(8);

        expectCode(auth(get("/lrt/events/registration/mine").param("userId", "8"), token), "200");
        verify(registrations).countMine(7);
        verify(registrations).mine(7, 10, 0L);
        verify(registrations, never()).countMine(8);
    }

    @Test
    void cancellationUsesAuthenticatedUserAndStaffCannotRegister() throws Exception {
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(events.lockById(5)).thenReturn(5);
        LocalDateTime future = LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur")).plusDays(2);
        DateTimeFormatter format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
        when(events.registrationDetails(5)).thenReturn(Map.of(
                "status", "PUBLISHED", "capacity", 10, "registeredCount", 1, "registrationOpen", 1,
                "registrationDeadline", future.minusDays(1).format(format), "startTime", future.format(format)));

        expectCode(auth(delete("/lrt/events/registration/5").param("userId", "8"), userToken()), "404");
        verify(registrations).cancel(5, 7);
        verify(registrations, never()).cancel(5, 8);

        expectCode(auth(post("/lrt/events/registration/5"), staffToken()), "403");
        verify(registrations, never()).create(anyInt(), anyInt());

        when(registrations.create(5, 7)).thenReturn(1);
        when(attendance.activeRegistration(5, 7)).thenReturn(31);
        when(attendance.receipt(31)).thenReturn(Map.of("registrationId",31));
        expectCode(auth(post("/lrt/events/registration/5").param("userId", "8"), userToken()), "200");
        verify(registrations).create(5, 7);
    }

    @Test
    void administratorCanAccessEventRegistrationRoster() throws Exception {
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(registrations.countRoster(5)).thenReturn(1L);
        when(registrations.roster(5, 10, 0L)).thenReturn(List.of(Map.of("id", 31, "userId", 7)));

        expectCode(auth(get("/lrt/events/admin/registrations/5"), adminToken()), "200")
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].userId").value(7));
        verify(registrations).roster(5, 10, 0L);
    }

    @Test
    void registrationStatusIsAuthenticatedAndBindsCommaSeparatedIds() throws Exception {
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(registrations.personalStatus(7,List.of(5,6))).thenReturn(List.of(Map.of("eventId",5,"registrationStatus","REGISTERED")));
        expectCode(get("/lrt/events/registration/status").param("eventIds","5,6"), "401");
        expectCode(auth(get("/lrt/events/registration/status").param("eventIds","5,6"), staffToken()), "403");
        expectCode(auth(get("/lrt/events/registration/status").param("eventIds","5,6").param("userId","8"), userToken()), "200")
                .andExpect(jsonPath("$.data[0].eventId").value(5))
                .andExpect(jsonPath("$.data[0].registrationStatus").value("REGISTERED"));
        verify(registrations).personalStatus(7,List.of(5,6));
        verify(registrations,never()).personalStatus(eq(8),anyList());
    }

    @Test
    void attendanceUsesAuthenticatedIdentityAndRejectsUnassignedStaff() throws Exception {
        expectCode(get("/lrt/events/attendance/events"), "401");
        expectCode(auth(get("/lrt/events/attendance/events"), userToken()), "403");
        expectCode(auth(get("/lrt/events/attendance/roster/5"), staffToken()), "403");
        expectCode(auth(post("/lrt/events/attendance/pass/5"), staffToken()), "403");

        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(events.lockById(5)).thenReturn(5);
        when(events.registrationDetails(5)).thenReturn(Map.of("status", "PUBLISHED",
                "title", "Event", "venue", "Hall", "startTime", "2000-01-01 00:00:00", "endTime", "2099-01-01 00:00:00"));
        when(attendance.activeRegistration(5,7)).thenReturn(31);
        when(attendance.existingToken(31)).thenReturn("a".repeat(64));
        when(attendance.receipt(31)).thenReturn(Map.of("registrationId",31));
        expectCode(auth(post("/lrt/events/attendance/pass/5").param("userId","8"), userToken()), "200")
                .andExpect(jsonPath("$.data.passCode").value("LRT-PASS:"+"a".repeat(64)));
        verify(attendance).activeRegistration(5,7);
        verify(attendance,never()).activeRegistration(5,8);
        expectCode(auth(post("/lrt/events/attendance/check-in/5")
                .contentType("application/json").content("{\"passCode\":\"LRT-PASS:"+"a".repeat(64)+"\"}"),staffToken()),"403");
        verify(attendance,never()).checkIn(anyInt(),anyString(),anyInt());
    }

    @Test
    void logisticsRejectsNonMembersAndTaskUpdatesByWrongAssignee() throws Exception {
        when(logistics.schemaColumnCount()).thenReturn(14);
        String worker = staffToken();
        expectCode(auth(get("/lrt/events/logistics/board/5"), worker), "403");
        verify(logistics, never()).event(5);

        when(logistics.memberCount(5, 4)).thenReturn(1);
        when(logistics.lockEvent(5)).thenReturn(5);
        when(logistics.task(5, 12)).thenReturn(Map.of("staffId", 6));
        expectCode(auth(body(put("/lrt/events/logistics/5/tasks/12/status"),
                Map.of("status", "COMPLETED")), worker), "403");
        verify(logistics, never()).updateStatus(anyInt(), anyInt(), anyString(), anyBoolean(), anyInt());

        when(logistics.task(5, 12)).thenReturn(Map.of("staffId", 4));
        when(logistics.updateStatus(5, 12, "COMPLETED", false, 4)).thenReturn(1);
        expectCode(auth(body(put("/lrt/events/logistics/5/tasks/12/status"),
                Map.of("status", "COMPLETED")), worker), "200");
        verify(logistics).updateStatus(5, 12, "COMPLETED", false, 4);
    }

    @Test
    void communityAccountsCannotReadTeamAnalyticsOrExport() throws Exception {
        String token = userToken();
        for (String path : List.of("/lrt/events/logistics/list", "/lrt/events/analytics/overview",
                "/lrt/events/analytics/export/csv", "/lrt/events/analytics/export/pdf",
                "/lrt/events/management/overview", "/lrt/events/management/export/csv", "/lrt/events/management/export/pdf",
                "/lrt/feedback/admin/list")) {
            expectCode(auth(get(path), token), "403");
        }
        verifyNoInteractions(logistics, analytics, feedback, events);
    }

    @Test
    void staffCsvExportUsesTokenScopeAndPreventsSharedCaching() throws Exception {
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(logistics.schemaColumnCount()).thenReturn(14);
        Map<String, Object> summary = emptySummary();
        when(analytics.summary(anyMap())).thenReturn(summary);

        mvc.perform(auth(get("/lrt/events/analytics/export/csv")
                        .param("admin", "true").param("viewerId", "2"), staffToken()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.parseMediaType("text/csv")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "private, no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"event-analytics.csv\""));
        verify(analytics).summary(argThat(filters -> Boolean.FALSE.equals(filters.get("admin"))
                && Integer.valueOf(4).equals(filters.get("viewerId"))));
        verify(analytics, never()).list(anyMap());
    }

    @Test
    void accountDetailsAloneCannotIssueResetProof() throws Exception {
        expectCode(body(post("/auth/password-reset/verify"), Map.of(
                "role", "USER", "username", "member7", "email", "member@example.test")), "400");

        expectCode(body(post("/auth/password-reset/send-code"), Map.of(
                "role", "USER", "username", "member7", "email", "wrong@example.test")), "200");

        expectCode(body(post("/auth/password-reset/send-code"), Map.of(
                "role", "USER", "username", "unknown_member", "email", "member@example.test")), "200");
        verify(mail, never()).sendPasswordResetCode(anyString(), anyString());

        expectCode(body(post("/auth/password-reset/confirm"), Map.of(
                "resetToken", "a".repeat(43), "newPassword", "012345")), "400");
        verify(users, never()).setPassword(anyInt(), anyString());
    }

    @Test
    void administratorAndStaffCanRequestCodeWithoutPhone() throws Exception {
        Admin manager = managed(2, "ADMIN", adminHash);
        manager.setEmail("admin@example.test");
        Admin worker = managed(4, "STAFF", staffHash);
        worker.setEmail("staff@example.test");
        when(admins.selectByUsername("admin2")).thenReturn(manager);
        when(staff.selectByUsername("staff4")).thenReturn(worker);

        expectCode(body(post("/auth/password-reset/send-code"), Map.of(
                "role", "ADMIN", "username", "admin2", "email", "admin@example.test")), "200");
        expectCode(body(post("/auth/password-reset/send-code"), Map.of(
                "role", "STAFF", "username", "staff4", "email", "staff@example.test")), "200");

        verify(mail).sendPasswordResetCode(eq("admin@example.test"), matches("[0-9]{6}"));
        verify(mail).sendPasswordResetCode(eq("staff@example.test"), matches("[0-9]{6}"));
    }

    @Test
    void emailCodeAndResetProofCanOnlyBeUsedOnce() throws Exception {
        // A registered account without a telephone number can recover its password.
        when(users.findByUsername("member7")).thenAnswer(call -> {
            Map<String, Object> row = resident(7, userHash);
            row.put("phone", null);
            return row;
        });
        byte[] response = expectCode(body(post("/auth/password-reset/send-code"), Map.of(
                "role", "USER", "username", "member7", "email", "member@example.test")), "200")
                .andReturn().getResponse().getContentAsByteArray();

        JsonNode data = json.readTree(response).get("data");
        String challenge = data.get("challengeId").asText();
        assertFalse(data.has("resetToken"));
        assertFalse(data.has("code"));
        var codeCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mail).sendPasswordResetCode(eq("member@example.test"), codeCaptor.capture());
        String otp = codeCaptor.getValue();
        assertTrue(otp.matches("[0-9]{6}"));

        String wrong = otp.equals("000000") ? "000001" : "000000";
        expectCode(body(post("/auth/password-reset/verify"), Map.of(
                "challengeId", challenge, "code", wrong)), "400");

        byte[] verified = expectCode(body(post("/auth/password-reset/verify"), Map.of(
                "challengeId", challenge, "code", otp)), "200")
                .andReturn().getResponse().getContentAsByteArray();
        String proof = json.readTree(verified).get("data").get("resetToken").asText();
        assertEquals(43, proof.length());
        expectCode(body(post("/auth/password-reset/verify"), Map.of(
                "challengeId", challenge, "code", otp)), "400");

        // Mistyped passwords do not consume the email-verified reset proof.
        for (Object invalid : List.of("", "12345", "a".repeat(73), "中".repeat(25), "aB 12!", "abcde\t", "12345 ", "aB\u00a012!", 123456)) {
            expectCode(body(post("/auth/password-reset/confirm"), Map.of(
                    "resetToken", proof, "newPassword", invalid)), "422")
                    .andExpect(jsonPath("$.msg").value("New password must contain at least 6 characters, no spaces, and at most 72 UTF-8 bytes"));
        }
        verify(users, never()).setPassword(anyInt(), anyString());

        when(users.findByIdForUpdate(7)).thenAnswer(call -> resident(7, userHash));
        when(users.setPassword(eq(7), anyString())).thenAnswer(call -> {
            userHash = call.getArgument(1);
            return 1;
        });
        expectCode(body(post("/auth/password-reset/confirm"), Map.of(
                "resetToken", proof, "newPassword", "aB12!#Longer", "id", 8, "role", "ADMIN")), "200");
        expectCode(body(post("/auth/password-reset/confirm"), Map.of(
                "resetToken", proof, "newPassword", "654321")), "400");

        verify(users, times(1)).setPassword(eq(7), anyString());
        verify(users, never()).setPassword(eq(8), anyString());
        assertTrue(encoder.matches("aB12!#Longer", userHash));
        expectCode(body(post("/login"), Map.of(
                "role", "USER", "username", "member7", "password", "aB12!#Longer")), "200");
    }

    private ResultActions expectCode(MockHttpServletRequestBuilder request, String code) throws Exception {
        // The existing API uses HTTP 200 with a business result code for handled exceptions.
        return mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(Constants.TOKEN, token);
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Map<String, ?> data)
            throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(data));
    }

    private String login(String username, String role) throws Exception {
        byte[] content = expectCode(body(post("/login"), Map.of(
                "username", username, "password", PASSWORD, "role", role)), "200")
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.role").value(role))
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode data = json.readTree(content).get("data");
        assertTrue(data.get("token").isTextual());
        return data.get("token").asText();
    }

    private String userToken() {
        return tokens.createToken("7-USER", userHash);
    }

    private String staffToken() {
        return tokens.createToken("4-STAFF", staffHash);
    }

    private String adminToken() {
        return tokens.createToken("2-ADMIN", adminHash);
    }

    private Map<String, Object> resident(int id, String hash) {
        return new LinkedHashMap<>(Map.of("id", id, "role", "USER", "username", "member" + id,
                "name", "Resident", "password", hash, "email", "member@example.test",
                "phone", "60123456789"));
    }

    private Admin managed(int id, String role, String hash) {
        Admin row = new Admin();
        row.setId(id);
        row.setRole(role);
        row.setUsername(role.toLowerCase(java.util.Locale.ROOT) + id);
        row.setName("Test account");
        row.setPassword(hash);
        return row;
    }

    private byte[] tinyPng() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            assertTrue(ImageIO.write(image, "png", bytes));
            return bytes.toByteArray();
        }
    }

    private Map<String, Object> emptySummary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        for (String field : List.of("totalEvents", "draftEvents", "publishedEvents", "cancelledEvents",
                "capacity", "registeredCount", "cancelledCount", "checkedInCount", "committeeCount",
                "taskCount", "pendingCount", "inProgressCount", "completedCount")) {
            summary.put(field, 0);
        }
        return summary;
    }
}
