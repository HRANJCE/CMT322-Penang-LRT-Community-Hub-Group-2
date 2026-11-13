package com.example;

import com.example.controller.FeedbackController;
import com.example.exception.CustomException;
import com.example.mapper.*;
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
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class FeedbackPhase5Test {
    @Mock
    FeedbackMapper mapper;
    @Mock
    FeedbackLocaleMapper locale;
    @Mock
    FeedbackMapMapper maps;
    @Mock
    ConstructionMapper construction;
    @Mock
    Phase5Service phase5;
    @Mock
    HttpServletRequest request;
    @InjectMocks
    FeedbackController controller;

    @Test
    void newFeedbackUsesTheGeneratedHistoryPrimaryKey() {
        when(request.getAttribute("authenticatedRole")).thenReturn("USER");
        when(request.getAttribute("authenticatedId")).thenReturn(7);
        doAnswer((inv) -> {
            ((Map<String, Object>)inv.getArgument(0)).put("id", 42);
            return 1;
        }).when(mapper).create(anyMap());
        doAnswer((inv) -> {
            ((Map<String, Object>)inv.getArgument(0)).put("id", 57);
            return 1;
        }).when(mapper).log(anyMap());
        var input = new HashMap<String, Object>();
        input.put("title", "Road closure");
        input.put("description", "Traffic blocked");
        input.put("location", "Penang");
        input.put("category", "ROAD_ACCESS");
        assertEquals("200", controller.submit(input, request).getCode());
        verify(locale).history(57, "en");
        verify(phase5).team(anyString(), anyString(), eq(42));
    }

    @Test
    void residentCannotReplyToSomebodyElsesCase() {
        when(request.getAttribute("authenticatedRole")).thenReturn("USER");
        when(request.getAttribute("authenticatedId")).thenReturn(7);
        when(mapper.byId(42)).thenReturn(Map.of("userId", 88, "status", "CLOSED"));
        assertThrows(CustomException.class, () ->controller.residentReply(42, Map.of("reply", "test"), request));
        verify(mapper, never()).reopen(anyInt(), anyString());
    }

    @Test
    void closingCaseUsesGeneratedHistoryIdAndNotifiesOwner() {
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "IN_PROGRESS"));
        when(request.getAttribute("authenticatedRole")).thenReturn("STAFF");
        doAnswer((inv) -> {
            ((Map<String, Object>)inv.getArgument(0)).put("id", 81);
            return 1;
        }).when(mapper).log(anyMap());
        assertEquals("200", controller.status(42, Map.of("status", "RESOLVED", "reply", "Reviewed"),
                request).getCode());
        verify(phase5).requireStaff(request);
        verify(locale).history(81, "en");
        verify(phase5).resident(eq(7), anyString(), anyString(), eq(42));
    }
}
