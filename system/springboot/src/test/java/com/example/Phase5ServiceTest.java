package com.example;

import com.example.exception.CustomException;
import com.example.mapper.Phase5Mapper;
import com.example.service.Phase5Service;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class Phase5ServiceTest {
    @Mock
    Phase5Mapper mapper;
    @Mock
    HttpServletRequest request;
    @InjectMocks
    Phase5Service phase5;

    @Test
    void attachRejectsUnknownAndDuplicateImageIds() {
        when(mapper.attach(42, 7, 5)).thenReturn(1);
        assertThrows(CustomException.class, () ->phase5.attach(42, 7, List.of(5, 5)));
        verify(mapper, times(1)).attach(42, 7, 5);
    }

    @Test
    void associationLinksImageToCaseHistory() {
        when(mapper.attach(42, 7, 5)).thenReturn(1);
        when(mapper.markAttachmentHistory(5, 42, 57)).thenReturn(1);
        assertEquals(1, phase5.attachEvidence(42, 7, List.of(5), 57));
        verify(mapper).markAttachmentHistory(5, 42, 57);
    }

    @Test
    void uploadOwnershipEnforcedOnAssociation() {
        assertThrows(CustomException.class, () ->phase5.attach(42, 7, List.of(99)));
    }

    @Test
    void userCannotReadOtherUsersImage() {
        when(request.getAttribute("authenticatedRole")).thenReturn("USER");
        when(request.getAttribute("authenticatedId")).thenReturn(7);
        when(mapper.attachment(10)).thenReturn(Map.of("id", 10, "feedbackId", 42, "userId", 99));
        assertThrows(CustomException.class, () ->phase5.attachment(10, request));
    }

    @Test
    void staffCanOnlySeeSubmittedImages() {
        when(request.getAttribute("authenticatedRole")).thenReturn("STAFF");
        when(mapper.attachment(10)).thenReturn(Map.of("id", 10, "userId", 99));
        assertThrows(CustomException.class, () ->phase5.attachment(10, request));
    }
}
