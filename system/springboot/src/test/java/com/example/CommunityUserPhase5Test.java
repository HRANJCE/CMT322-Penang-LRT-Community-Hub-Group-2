package com.example;

import com.example.exception.CustomException;
import com.example.mapper.CommunityUserMapper;
import com.example.service.AccountUsernameService;
import com.example.service.CommunityUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommunityUserPhase5Test {
    @Mock
    CommunityUserMapper mapper;
    @Mock
    AccountUsernameService accountUsernameService;
    @InjectMocks
    CommunityUserService service;

    @Test
    void profileUpdatesCannotOverrideRolesOrId() {
        when(mapper.findById(7)).thenReturn(new HashMap<>(Map.of("id", 7, "username", "member",
                "password", "secret", "role", "USER", "name", "Resident")));
        Map<String, Object> input = new HashMap<>(Map.of("id", 999, "role", "ADMIN", "name",
                "Updated", "phone", "1234", "email", "user@example.com"));
        service.updateProfile(7, input);
        verify(mapper).updateProfile(7, "Updated", "1234", "user@example.com", null);
    }

    @Test
    void profileAcceptsHostIndependentUploadedAvatar() {
        when(mapper.findById(7)).thenReturn(new HashMap<>(Map.of("id", 7, "name", "Resident")));
        String avatar = "/files/download/1234.png";
        service.updateProfile(7, Map.of("name", "Resident", "avatar", avatar));
        verify(mapper).updateProfile(7, "Resident", null, null, avatar);
    }

    @Test
    void registrationClaimsUsernameAcrossAllAccountTypes() {
        when(mapper.create(anyMap())).thenAnswer(invocation -> {
            Map<String, Object> row = invocation.getArgument(0);
            row.put("id", 23);
            return 1;
        });
        Map<String, Object> input = new HashMap<>();
        input.put("username", "resident23");
        input.put("password", "valid-password");
        input.put("name", "Resident");
        input.put("email", "resident@example.com");
        input.put("phone", "60123456789");

        service.register(input);

        verify(accountUsernameService).claim("resident23", "COMMUNITY_USER", 23);
        verify(mapper).create(anyMap());
    }

    @Test
    void invalidPreviousPasswordCannotChangePassword() {
        var encoded = new BCryptPasswordEncoder().encode("old-password");
        when(mapper.findById(7)).thenReturn(Map.of("id", 7, "password", encoded));
        assertThrows(CustomException.class, () ->service.changePassword(7, "not-the-old-password",
                "new-password"));
        verify(mapper, never()).setPassword(anyInt(), anyString());
    }
}
