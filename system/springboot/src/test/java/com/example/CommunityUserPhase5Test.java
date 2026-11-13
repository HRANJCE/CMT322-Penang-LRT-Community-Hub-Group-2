package com.example;

import com.example.exception.CustomException;
import com.example.mapper.CommunityUserMapper;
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
    void invalidPreviousPasswordCannotChangePassword() {
        var encoded = new BCryptPasswordEncoder().encode("old-password");
        when(mapper.findById(7)).thenReturn(Map.of("id", 7, "password", encoded));
        assertThrows(CustomException.class, () ->service.changePassword(7, "not-the-old-password",
                "new-password"));
        verify(mapper, never()).setPassword(anyInt(), anyString());
    }
}
