package com.example.service;

import com.example.exception.CustomException;
import com.example.mapper.CommunityUserMapper;
import com.example.utils.TokenUtils;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CommunityUserService {

    @Resource
    private TokenUtils tokenUtils;

    @Resource
    private CommunityUserMapper users;

    @Resource
    private AccountUsernameService accountUsernameService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private static final Set<String> TYPES = Set.of("RESIDENT", "COMMUTER", "BUSINESS");
    private static final Pattern LOGIN = Pattern.compile("[A-Za-z0-9_]{4,40}");

    @Transactional
    public void register(Map<String, Object> input) {
        String username = str(input.get("username"));
        String password = input.get("password") == null ? "" : input.get("password").toString();
        String name = str(input.get("name"));
        String stakeholder = str(input.getOrDefault("stakeholderType", "RESIDENT")).toUpperCase(Locale.ROOT);
        String email = str(input.get("email"));
        String phone = str(input.get("phone"));
        if (!LOGIN.matcher(username).matches() || password.length() < 8 || password.length() > 72 ||
                name.isBlank() || name.length() > 80 || !TYPES.contains(stakeholder)) {
            throw new CustomException("400",
                    "Please use a 4-40 character username, password of 8-72 characters and valid name/type");
        }
        if (email.length() > 120 || !email.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$")) {
            throw new CustomException("400", "Valid email is required");
        }
        if (phone.length() > 32 || !phone.replaceAll("[^0-9]", "").matches("[0-9]{6,20}")) {
            throw new CustomException("400", "Valid phone is required");
        }
        Map<String, Object> user = new HashMap<>();
        user.put("username", username);
        user.put("password", encoder.encode(password));
        user.put("name", name);
        user.put("stakeholderType", stakeholder);
        user.put("email", email);
        user.put("phone", phone);
        if (users.create(user) != 1 || !(user.get("id") instanceof Number generatedId)) {
            throw new CustomException("500", "Account could not be created");
        }
        accountUsernameService.claim(username, "COMMUNITY_USER", generatedId.intValue());
    }

    public Map<String, Object> login(String username, String password) {
        Map<String, Object> found = users.findByUsername(username);
        if (found == null || !encoder.matches(password, String.valueOf(found.get("password")))) {
            throw new CustomException("401", "Incorrect username or password");
        }
        Map<String, Object> account = new LinkedHashMap<>(found);
        account.remove("password");
        account.put("token", tokenUtils.createToken(found.get("id") + "-USER",
                String.valueOf(found.get("password"))));
        return account;
    }

    public Map<String, Object> findById(int id) {
        return users.findById(id);
    }

    public Map<String, Object> publicProfile(int id) {
        Map<String, Object> row = users.findById(id);
        if (row == null) {
            throw new CustomException("404", "Account not found");
        }
        Map<String, Object> safe = new LinkedHashMap<>(row);
        safe.remove("password");
        return safe;
    }

    public Map<String, Object> updateProfile(int id, Map<String, Object> body) {
        Map<String, Object> me = users.findById(id);
        if (me == null) {
            throw new CustomException("404", "Account not found");
        }
        String name = str(body.get("name"));
        String email = str(body.get("email"));
        String phone = str(body.get("phone"));
        String avatar = str(body.get("avatar"));
        if (name.isBlank() || name.length() > 80 || email.length() > 120 || phone.length() > 32 ||
                avatar.length() > 255 || (!email.isBlank() && !email.matches("^[^@ ]+@[^@ ]+\\.[^@ ]+$")) ||
                (!avatar.isBlank() && !avatar.matches("^https?://[^ ]+/files/download/[A-Za-z0-9._-]+$"))) {
            throw new CustomException("400", "Invalid profile fields");
        }
        users.updateProfile(id, name, phone.isBlank() ? null : phone, email.isBlank() ? null : email,
                avatar.isBlank() ? null : avatar);
        return publicProfile(id);
    }

    public void changePassword(int id, String oldPassword, String newPassword) {
        Map<String, Object> me = users.findById(id);
        if (me == null || !encoder.matches(oldPassword, String.valueOf(me.get("password")))) {
            throw new CustomException("400", "Old password incorrect");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72 ||
                newPassword.equals(oldPassword)) {
            throw new CustomException("400", "Invalid new password");
        }
        users.setPassword(id, encoder.encode(newPassword));
    }

    public void resetPassword(int id, String newPassword) {
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72) {
            throw new CustomException("400", "Invalid new password");
        }
        users.setPassword(id, encoder.encode(newPassword));
    }

    public static String str(Object value) {
        return value == null ? "" : value.toString().trim();
    }
}
