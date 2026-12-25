package com.example;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.example.common.Constants;
import com.example.common.config.JWTInterceptor;
import com.example.common.config.JwtConfig;
import com.example.entity.Account;
import com.example.entity.Admin;
import com.example.exception.CustomException;
import com.example.mapper.AdminMapper;
import com.example.mapper.CommunityUserMapper;
import com.example.mapper.StaffMapper;
import com.example.service.AdminService;
import com.example.service.AuthSessionService;
import com.example.controller.AuthSessionController;
import com.example.service.CommunityUserService;
import com.example.service.StaffService;
import com.example.utils.JwtSecret;
import com.example.utils.TokenUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtSecurityTest {

    @TempDir
    Path directory;

    private JwtConfig config;
    private TokenUtils tokens;
    private JWTInterceptor interceptor;
    private AuthSessionService sessions;
    private AdminMapper adminMapper;
    private StaffMapper staffMapper;
    private CommunityUserMapper userMapper;
    private AdminService admins;
    private StaffService staff;
    private CommunityUserService users;

    @BeforeEach
    void setUp() throws IOException {
        config = new JwtConfig("", directory.resolve("jwt-secret").toString());
        sessions = new AuthSessionService();
        tokens = new TokenUtils(config, sessions);
        interceptor = new JWTInterceptor();
        adminMapper = mock(AdminMapper.class);
        staffMapper = mock(StaffMapper.class);
        userMapper = mock(CommunityUserMapper.class);

        admins = new AdminService();
        staff = new StaffService();
        users = new CommunityUserService();
        ReflectionTestUtils.setField(admins, "adminMapper", adminMapper);
        ReflectionTestUtils.setField(staff, "staffMapper", staffMapper);
        ReflectionTestUtils.setField(users, "users", userMapper);
        ReflectionTestUtils.setField(admins, "tokenUtils", tokens);
        ReflectionTestUtils.setField(staff, "tokenUtils", tokens);
        ReflectionTestUtils.setField(users, "tokenUtils", tokens);
        ReflectionTestUtils.setField(interceptor, "admins", admins);
        ReflectionTestUtils.setField(interceptor, "staff", staff);
        ReflectionTestUtils.setField(interceptor, "users", users);
        ReflectionTestUtils.setField(interceptor, "tokenUtils", tokens);
    }

    @Test
    void allRolesCanSignInWithIndependentTokens() {
        String password = "test-password";
        String hash = new BCryptPasswordEncoder().encode(password);
        Admin admin = managedAccount("ADMIN", hash);
        Admin worker = managedAccount("STAFF", hash);
        Map<String, Object> member = Map.of("id", 7, "username", "member", "role", "USER", "password", hash);

        when(adminMapper.selectByUsername("admin")).thenReturn(admin);
        when(adminMapper.selectById(7)).thenReturn(admin);
        when(staffMapper.selectByUsername("staff")).thenReturn(worker);
        when(staffMapper.selectById(7)).thenReturn(worker);
        when(userMapper.findByUsername("member")).thenReturn(member);
        when(userMapper.findById(7)).thenReturn(member);

        String adminToken = admins.login(loginAccount("admin", "ADMIN", password)).getToken();
        String staffToken = staff.login(loginAccount("staff", "STAFF", password)).getToken();
        Map<String, Object> userAccount = users.login("member", password);
        String userToken = String.valueOf(userAccount.get("token"));
        assertFalse(userAccount.containsKey("password"));

        assertAuthenticated(adminToken, "ADMIN", "/admin/selectAll");
        assertAuthenticated(staffToken, "STAFF", "/lrt/feedback/admin/stats");
        assertAuthenticated(userToken, "USER", "/account/profile");
        assertNotEquals(adminToken, staffToken);
        assertNotEquals(staffToken, userToken);
        assertEquals("403", reject(userToken, "/admin/selectAll").getCode());
        assertEquals("403", reject(staffToken, "/admin/selectAll").getCode());
    }

    @Test
    void accountLookupFailureIsNotMisclassifiedAsExpiredJwt() {
        String token = tokens.createToken("7-USER", "password-hash");
        when(userMapper.findById(7)).thenThrow(new NullPointerException("simulated service error"));

        assertThrows(NullPointerException.class, () -> interceptor.preHandle(
                request(token, "/account/profile"), new MockHttpServletResponse(), new Object()));
    }

    @Test
    void passwordChangeInvalidatesOldToken() {
        String oldHash = "old-password-hash";
        String newHash = "new-password-hash";
        String oldToken = tokens.createToken("7-USER", oldHash);
        when(userMapper.findById(7)).thenReturn(Map.of("id", 7, "role", "USER", "password", oldHash));
        assertAuthenticated(oldToken, "USER", "/account/profile");

        when(userMapper.findById(7)).thenReturn(Map.of("id", 7, "role", "USER", "password", newHash));
        assertEquals("401", reject(oldToken, "/account/profile").getCode());
        assertAuthenticated(tokens.createToken("7-USER", newHash), "USER", "/account/profile");
    }

    @Test
    void legacySignatureAndTamperedTokenAreRejectedBeforeAccountLookup() {
        String oldHash = "old-password-hash";
        String legacy = JWT.create().withAudience("7-USER")
                .withExpiresAt(Date.from(Instant.now().plusSeconds(60)))
                .sign(Algorithm.HMAC256(oldHash));
        assertEquals("401", reject(legacy, "/account/profile").getCode());

        String valid = tokens.createToken("7-USER", oldHash);
        String[] parts = valid.split("\\.");
        char first = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + parts[1] + "." + first + parts[2].substring(1);
        assertEquals("401", reject(tampered, "/account/profile").getCode());
        verifyNoInteractions(adminMapper, staffMapper, userMapper);
    }

    @Test
    void expiredOrIncompleteTokensAreRejected() {
        String version = config.credentialVersion("7-USER", "password-hash");
        String expired = JWT.create().withJWTId("expired-session").withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, version)
                .withExpiresAt(Date.from(Instant.now().minusSeconds(60)))
                .sign(config.getAlgorithm());
        assertThrows(JWTVerificationException.class, () -> tokens.verifyToken(expired));

        String noExpiry = JWT.create().withJWTId("no-expiry-session").withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, version)
                .sign(config.getAlgorithm());
        assertThrows(JWTVerificationException.class, () -> tokens.verifyToken(noExpiry));

        String noVersion = JWT.create().withJWTId("no-version-session").withAudience("7-USER")
                .withExpiresAt(Date.from(Instant.now().plusSeconds(60)))
                .sign(config.getAlgorithm());
        assertThrows(JWTVerificationException.class, () -> tokens.verifyToken(noVersion));
    }

    @Test
    void localKeySurvivesRestartButSessionsDoNot() throws IOException {
        String token = tokens.createToken("7-ADMIN", "password-hash");
        JwtConfig restarted = new JwtConfig("", directory.resolve("jwt-secret").toString());
        TokenUtils restartedTokens = new TokenUtils(restarted, new AuthSessionService());
        assertEquals(JWT.decode(token).getId(), restarted.getVerifier().verify(token).getId());
        assertThrows(JWTVerificationException.class, () -> restartedTokens.verifyToken(token));
        String newToken = restartedTokens.createToken("7-ADMIN", "password-hash");
        var verified = restartedTokens.verifyToken(newToken);
        assertTrue(restartedTokens.matchesCredential(verified, "7-ADMIN", "password-hash"));
        assertEquals(32, Base64.getDecoder().decode(Files.readString(directory.resolve("jwt-secret"))).length);
    }

    @Test
    void repeatedSignInsHaveIndependentSessions() {
        String hash = "password-hash";
        when(userMapper.findById(7)).thenReturn(Map.of("id", 7, "role", "USER", "password", hash));
        String first = tokens.createToken("7-USER", hash);
        String second = tokens.createToken("7-USER", hash);
        assertNotEquals(JWT.decode(first).getId(), JWT.decode(second).getId());
        assertAuthenticated(first, "USER", "/account/profile");
        assertAuthenticated(second, "USER", "/account/profile");
    }

    @Test
    void signedTokenWithoutSessionIdIsRejected() {
        String token = JWT.create().withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, config.credentialVersion("7-USER", "hash"))
                .withExpiresAt(Date.from(Instant.now().plusSeconds(60)))
                .sign(config.getAlgorithm());
        assertEquals("401", reject(token, "/account/profile").getCode());
        verifyNoInteractions(adminMapper, staffMapper, userMapper);
    }

    @Test
    void signedButUnregisteredSessionIsRejectedBeforeAccountLookup() {
        String token = JWT.create().withJWTId("unregistered-session")
                .withAudience("7-USER")
                .withClaim(JwtConfig.CREDENTIAL_VERSION, config.credentialVersion("7-USER", "hash"))
                .withExpiresAt(Date.from(Instant.now().plusSeconds(60)))
                .sign(config.getAlgorithm());
        assertEquals("401", reject(token, "/account/profile").getCode());
        verifyNoInteractions(adminMapper, staffMapper, userMapper);
    }

    @Test
    void configuredKeyOverridesLocalFileWithoutWritingIt() throws IOException {
        String configured = Base64.getEncoder().encodeToString(new byte[32]);
        Path unused = directory.resolve("unused-secret");
        JwtSecret secret = JwtSecret.load(configured, unused);
        assertArrayEquals(new byte[32], secret.signingKey());
        assertFalse(Files.exists(unused));
        assertThrows(IllegalArgumentException.class, () -> JwtSecret.load("short", unused));
    }

    @Test
    void logoutRejectsReplayAndPreservesOtherSession() {
        String hash = "password-hash";
        when(userMapper.findById(7)).thenReturn(Map.of("id", 7, "role", "USER", "password", hash));
        String first = tokens.createToken("7-USER", hash);
        String second = tokens.createToken("7-USER", hash);
        MockHttpServletRequest request = request(first, "/auth/session/logout");
        request.setMethod("POST");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        AuthSessionController controller = new AuthSessionController(sessions);
        assertEquals("200", controller.logout(request).getCode());
        assertEquals("401", reject(first, "/account/profile").getCode());
        assertThrows(CustomException.class, () -> controller.activity(request));
        assertAuthenticated(second, "USER", "/account/profile");
    }

    @Test
    void sessionEndpointsRequireVerifiedIdentity() {
        AuthSessionController controller = new AuthSessionController(sessions);
        MockHttpServletRequest request = request("unverified", "/auth/session/status");
        assertEquals("401", assertThrows(CustomException.class, () -> controller.status(request)).getCode());
        assertEquals("401", assertThrows(CustomException.class, () -> controller.activity(request)).getCode());
        assertEquals("401", assertThrows(CustomException.class, () -> controller.logout(request)).getCode());
        String hash = "password-hash";
        when(userMapper.findById(7)).thenReturn(Map.of("id", 7, "role", "USER", "password", hash));
        MockHttpServletRequest valid = request(tokens.createToken("7-USER", hash), "/auth/session/status");
        assertTrue(interceptor.preHandle(valid, new MockHttpServletResponse(), new Object()));
        assertEquals("200", controller.status(valid).getCode());
        assertEquals("200", controller.activity(valid).getCode());
    }

    private Admin managedAccount(String role, String hash) {
        Admin account = new Admin();
        account.setId(7);
        account.setRole(role);
        account.setPassword(hash);
        return account;
    }

    private Account loginAccount(String username, String role, String password) {
        Account account = new Account();
        account.setUsername(username);
        account.setRole(role);
        account.setPassword(password);
        return account;
    }

    private MockHttpServletRequest request(String token, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.addHeader(Constants.TOKEN, token);
        return request;
    }

    private void assertAuthenticated(String token, String role, String path) {
        MockHttpServletRequest request = request(token, path);
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        assertEquals(role, request.getAttribute("authenticatedRole"));
        assertEquals(7, request.getAttribute("authenticatedId"));
    }

    private CustomException reject(String token, String path) {
        return assertThrows(CustomException.class, () -> interceptor.preHandle(
                request(token, path), new MockHttpServletResponse(), new Object()));
    }
}
