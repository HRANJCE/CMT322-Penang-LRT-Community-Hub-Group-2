package com.example;

import com.example.controller.FeedbackController;
import com.example.exception.CustomException;
import com.example.mapper.*;
import com.example.service.FeedbackService;
import com.example.service.Phase5Service;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.lang.reflect.Method;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class FeedbackPhase5Test {
    @Mock FeedbackMapper mapper;
    @Mock FeedbackLocaleMapper locale;
    @Mock StationFeedbackMapper stations;
    @Mock FeedbackMapMapper maps;
    @Mock ConstructionMapper construction;
    @Mock Phase5Service phase5;
    @Mock HttpServletRequest request;
    @InjectMocks FeedbackService feedback;

    private FeedbackController controller;

    @BeforeEach
    void setUp() {
        controller = new FeedbackController();
        ReflectionTestUtils.setField(controller, "feedback", feedback);
    }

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

    @Test
    void submissionPreservesLocationEvidenceAndPublication() {
        session(7, "USER");
        when(request.getHeader("X-Language")).thenReturn("zh-CN");
        doAnswer(invocation -> {
            ((Map<String, Object>) invocation.getArgument(0)).put("id", 42);
            return 1;
        }).when(mapper).create(anyMap());
        historyId(57);
        Map<String, Object> input = new HashMap<>(Map.of(
                "title", "Road closure", "description", "Traffic blocked",
                "location", "Penang", "category", "ROAD_ACCESS"));
        input.put("stationCode", " s02 ");
        input.put("latitude", "5.4");
        input.put("longitude", "100.3");
        input.put("shareStationPublic", true);
        input.put("showOnMap", true);
        input.put("attachmentIds", List.of(11));

        assertEquals(Map.of("id", 42), controller.submit(input, request).getData());
        verify(stations).create(42, "S02", true);
        verify(maps).create(42, new BigDecimal("5.4"), new BigDecimal("100.3"), true);
        verify(mapper).requestPublication(42);
        verify(locale).author(42, "zh");
        verify(locale).history(57, "en");
        verify(phase5).attachEvidence(42, 7, List.of(11), 57);
        verify(phase5).audit(request, "FEEDBACK_SUBMIT", "community_feedback", 42, null);
    }

    @Test
    void invalidLocationIsRejectedBeforeCreatingFeedback() {
        session(7, "USER");
        Map<String, Object> input = new HashMap<>(Map.of(
                "title", "Road closure", "description", "Traffic blocked",
                "location", "Penang", "category", "ROAD_ACCESS"));
        input.put("stationCode", "INVALID");
        assertEquals("400", assertThrows(CustomException.class,
                () -> controller.submit(input, request)).getCode());
        input.put("stationCode", "S02");
        input.put("latitude", "5.4");
        assertEquals("400", assertThrows(CustomException.class,
                () -> controller.submit(input, request)).getCode());
        input.put("longitude", "181");
        assertEquals("400", assertThrows(CustomException.class,
                () -> controller.submit(input, request)).getCode());
        verify(mapper, never()).create(anyMap());
        verifyNoInteractions(stations, maps, locale, phase5);
    }

    @Test
    void residentReplyReopensCaseAndLinksEvidence() {
        session(7, "USER");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "CLOSED",
                "version", 4, "assignedStaffId", 3));
        when(mapper.residentUpdate(42, "CLOSED", "UNDER_REVIEW", 4)).thenReturn(1);
        when(phase5.attachEvidence(42, 7, List.of(11), 90)).thenReturn(1);
        historyId(90);

        assertEquals("200", controller.residentReply(42, Map.of(
                "version", 4, "reply", "Still blocked", "attachmentIds", List.of(11)), request).getCode());
        verify(locale).history(90, "en");
        verify(phase5).teamForCase(eq(3), anyString(), anyString(), eq(42));
        verify(phase5).audit(request, "FEEDBACK_REPLY", "community_feedback", 42, "Evidence: 1");
    }

    @Test
    void staffCanClaimUnassignedCase() {
        session(4, "STAFF");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "SUBMITTED", "version", 0));
        when(mapper.claim(42, 4, 0)).thenReturn(1);
        historyId(91);

        assertEquals("200", controller.claim(42, Map.of("version", 0), request).getCode());
        verify(locale).history(91, "en");
        verify(phase5).resident(eq(7), anyString(), anyString(), eq(42));
        verify(phase5).audit(request, "FEEDBACK_CLAIM", "community_feedback", 42, null);
    }

    @Test
    void administratorCanAssignCaseToExistingStaff() {
        session(2, "ADMIN");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "SUBMITTED", "version", 0));
        when(mapper.staffAccounts()).thenReturn(List.of(Map.of("id", 4)));
        when(mapper.assign(42, 4, 0)).thenReturn(1);
        historyId(92);

        assertEquals("200", controller.assign(42, Map.of("version", 0, "staffId", 4), request).getCode());
        verify(phase5).notifyAssignee(eq(4), anyString(), anyString(), eq(42));
        verify(phase5).audit(request, "FEEDBACK_ASSIGN", "community_feedback", 42, "4");
    }

    @Test
    void concurrentUpdateDoesNotRecordSuccess() {
        session(4, "STAFF");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 7, "status", "IN_PROGRESS",
                "version", 2, "assignedStaffId", 4));
        when(mapper.changeStatus(42, "IN_PROGRESS", "PENDING_APPROVAL", "Investigated", 2, 4))
                .thenReturn(0);
        CustomException exception = assertThrows(CustomException.class, () -> controller.status(42,
                Map.of("status", "PENDING_APPROVAL", "reply", "Investigated", "version", 2), request));

        assertEquals("409", exception.getCode());
        verify(mapper, never()).log(anyMap());
        verifyNoInteractions(locale);
        verify(phase5).requireStaff(request);
        verifyNoMoreInteractions(phase5);
    }

    @Test
    void listAndStatsPreserveResponseFields() {
        List<Map<String, Object>> records = List.of(Map.of("id", 42, "title", "Road closure"));
        when(mapper.filtered("SUBMITTED", "ROAD_ACCESS", "Road", 100, 0)).thenReturn(records);
        when(mapper.filteredCount("SUBMITTED", "ROAD_ACCESS", "Road")).thenReturn(1);
        when(mapper.total()).thenReturn(5);
        when(mapper.pending()).thenReturn(3);

        assertEquals(Map.of("records", records, "total", 1, "pageNum", 1, "pageSize", 100),
                controller.all(request, 0, 200, "SUBMITTED", "ROAD_ACCESS", " Road ").getData());
        assertEquals(Map.of("totalFeedback", 5, "pendingFeedback", 3), controller.stats(request).getData());
        verify(phase5, times(2)).requireStaff(request);
    }

    @Test
    void historyAndAttachmentAccessArePreserved() {
        session(7, "USER");
        when(mapper.byId(42)).thenReturn(Map.of("userId", 8));
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.history(42, request)).getCode());
        verify(mapper, never()).history(42);

        when(mapper.byId(42)).thenReturn(Map.of("userId", 7));
        List<Map<String, Object>> history = List.of(Map.of("id", 91));
        when(mapper.history(42)).thenReturn(history);
        assertEquals(history, controller.history(42, request).getData());
        List<Map<String, Object>> attachments = List.of(Map.of("id", 11));
        when(phase5.attachments(42, request, mapper)).thenReturn(attachments);
        assertEquals(attachments, controller.attachments(42, request).getData());
    }

    @Test
    void allMutationsRemainTransactionalInService() {
        Set<String> expected = Set.of("submit", "residentReply", "residentConfirm",
                "claim", "assign", "publication", "status",
                "requestMapDetails", "approveMapDetails", "publishMapReplies");
        Set<String> transactionalMethods = new HashSet<>();
        for (Method method : FeedbackService.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Transactional.class)) {
                transactionalMethods.add(method.getName());
            }
        }
        assertEquals(expected, transactionalMethods);
        for (Method method : FeedbackController.class.getDeclaredMethods()) {
            assertFalse(method.isAnnotationPresent(Transactional.class));
        }
    }
}
