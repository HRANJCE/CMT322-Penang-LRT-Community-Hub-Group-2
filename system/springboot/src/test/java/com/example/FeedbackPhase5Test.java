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
    @Mock FeedbackMapper mapper;
    @Mock FeedbackLocaleMapper locale;
    @Mock FeedbackMapMapper maps;
    @Mock ConstructionMapper construction;
    @Mock Phase5Service phase5;
    @Mock HttpServletRequest request;
    @InjectMocks FeedbackController controller;

    private void session(int id, String role) {
        lenient().when(request.getAttribute("authenticatedRole")).thenReturn(role);
        lenient().when(request.getAttribute("authenticatedId")).thenReturn(id);
    }

    private void historyId(int id) {
        doAnswer(invocation -> {
            ((Map<String, Object>) invocation.getArgument(0)).put("id", id);
            return 1;
        }).when(mapper).log(anyMap());
    }

    @Test
    void newFeedbackRecordsAuthorAndHistoryId() {
        session(7, "USER");
        doAnswer(invocation -> {
            ((Map<String, Object>) invocation.getArgument(0)).put("id", 42);
            return 1;
        }).when(mapper).create(anyMap());
        historyId(57);
        Map<String, Object> input = Map.of(
                "title", "Road closure", "description", "Traffic blocked",
                "location", "Penang", "category", "ROAD_ACCESS");
        assertEquals("200", controller.submit(input, request).getCode());
        verify(locale).history(57, "en");
        verify(phase5).team(anyString(), anyString(), eq(42));
    }

    @Test
    void residentCannotReplyToAnotherResidentsCase() {
        session(7, "USER");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 88, "status", "CLOSED", "version", 0));
        assertThrows(CustomException.class,
                () -> controller.residentReply(42, Map.of("reply", "test", "version", 0), request));
        verify(mapper, never()).residentUpdate(anyInt(), anyString(), anyString(), anyInt());
    }

    @Test
    void assignedStaffCanSubmitForApproval() {
        session(4, "STAFF");
        when(mapper.byId(42)).thenReturn(Map.of(
                "userId", 7, "status", "IN_PROGRESS", "version", 2, "assignedStaffId", 4));
        when(mapper.changeStatus(42, "IN_PROGRESS", "PENDING_APPROVAL", "Investigated", 2, 4))
                .thenReturn(1);
        historyId(81);
        assertEquals("200", controller.status(42, Map.of("status", "PENDING_APPROVAL",
                "reply", "Investigated", "version", 2), request).getCode());
        verify(locale).history(81, "en");
        verify(phase5).resident(eq(7), anyString(), anyString(), eq(42));
    }

    @Test
    void staffCannotApproveOrClose() {
        session(4, "STAFF");
        when(mapper.byId(42)).thenReturn(Map.of(
                "userId", 7, "status", "PENDING_APPROVAL", "version", 3, "assignedStaffId", 4));
        assertThrows(CustomException.class, () -> controller.status(42,
                Map.of("status", "RESOLVED", "reply", "Approved", "version", 3), request));
        verify(mapper, never()).changeStatus(anyInt(), anyString(), anyString(), anyString(), anyInt(), anyInt());
    }

    @Test
    void adminCanApproveAfterStaffSubmits() {
        session(2, "ADMIN");
        when(mapper.byId(42)).thenReturn(Map.of(
                "userId", 7, "status", "PENDING_APPROVAL", "version", 3));
        when(mapper.changeStatus(42, "PENDING_APPROVAL", "RESOLVED", "Checked", 3, 2)).thenReturn(1);
        historyId(82);
        assertEquals("200", controller.status(42,
                Map.of("status", "RESOLVED", "reply", "Checked", "version", 3), request).getCode());
        verify(phase5).resident(eq(7), anyString(), anyString(), eq(42));
    }

    @Test
    void staleVersionIsRejectedBeforeUpdatingDatabase() {
        session(4, "STAFF");
        when(mapper.byId(42)).thenReturn(Map.of(
                "userId", 7, "status", "IN_PROGRESS", "version", 5, "assignedStaffId", 4));
        assertThrows(CustomException.class, () -> controller.status(42,
                Map.of("status", "PENDING_APPROVAL", "reply", "Investigated", "version", 4), request));
        verify(mapper, never()).changeStatus(anyInt(), anyString(), anyString(), anyString(), anyInt(), anyInt());
    }

    @Test
    void residentCanConfirmResolvedCase() {
        session(7, "USER");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "RESOLVED", "version", 4));
        when(mapper.residentUpdate(42, "RESOLVED", "CLOSED", 4)).thenReturn(1);
        historyId(83);
        assertEquals("200", controller.residentConfirm(42, Map.of("version", 4), request).getCode());
        verify(locale).history(83, "en");
    }

    @Test
    void publicationNeedsAdministratorReview() {
        session(2, "ADMIN");
        when(mapper.byId(42)).thenReturn(Map.of(
                "userId", 7, "status", "SUBMITTED", "version", 1,
                "publicationStatus", "PENDING"));
        when(mapper.publicationRequested(42)).thenReturn(1);
        when(mapper.publish(42, 1, "APPROVED")).thenReturn(1);
        historyId(84);
        assertEquals("200", controller.publication(42,
                Map.of("version", 1, "decision", "APPROVED"), request).getCode());
        verify(mapper).publish(42, 1, "APPROVED");
    }
}
