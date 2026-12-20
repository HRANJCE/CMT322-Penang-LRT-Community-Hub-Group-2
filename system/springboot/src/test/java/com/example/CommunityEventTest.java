package com.example;

import com.example.controller.CommunityEventController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.service.CommunityEventService;
import com.example.service.Phase5Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CommunityEventTest {

    private CommunityEventMapper mapper;
    private CommunityEventService events;
    private CommunityEventController controller;
    private Phase5Service phase5;

    @BeforeEach
    void setUp() {
        mapper = mock(CommunityEventMapper.class);
        when(mapper.registrationSchemaColumnCount()).thenReturn(8);
        events = new CommunityEventService();
        ReflectionTestUtils.setField(events, "mapper", mapper);
        controller = new CommunityEventController();
        phase5 = mock(Phase5Service.class);
        ReflectionTestUtils.setField(controller, "events", events);
        ReflectionTestUtils.setField(controller, "phase5", phase5);
    }

    private Map<String, Object> event() {
        return new HashMap<>(Map.of("title", "Community briefing", "venue", "Community hall",
                "description", "Public information", "startTime", "2027-01-15 10:00:00",
                "endTime", "2027-01-15 11:00:00", "status", "DRAFT"));
    }

    private Map<String, Object> registrationFields() {
        return Map.of("capacity", 0, "registeredCount", 0L, "registrationOpen", 0);
    }

    private MockHttpServletRequest request(String role) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", role);
        request.setAttribute("authenticatedId", 1);
        return request;
    }

    @Test
    void publicListOnlyRequestsPublishedEvents() {
        when(mapper.count("PUBLISHED", "Hall")).thenReturn(1L);
        Map<String, Object> row = new HashMap<>(registrationFields());
        row.put("id", 3);
        when(mapper.list("PUBLISHED", "Hall", 10, 10L)).thenReturn(List.of(row));
        Map<?, ?> result = (Map<?, ?>) controller.listPublic(" Hall ", 2, 10).getData();
        assertEquals(1L, result.get("total"));
        assertEquals(List.of(row), result.get("list"));
        assertEquals(3, result.get("registrationVersion"));
        verify(mapper).list("PUBLISHED", "Hall", 10, 10L);
    }

    @Test
    void adminCanListDrafts() {
        when(mapper.list("DRAFT", "", 10, 0L)).thenReturn(List.of());
        assertEquals("200", controller.listAdmin("DRAFT", "", 1, 10, request("ADMIN")).getCode());
        verify(mapper).list("DRAFT", "", 10, 0L);
    }

    @Test
    void nonAdminsCannotReadOrChangeAdminEvents() {
        for (String role : List.of("USER", "STAFF", "")) {
            MockHttpServletRequest request = request(role);
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.listAdmin("", "", 1, 10, request)).getCode());
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.add(event(), request)).getCode());
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.update(1, event(), request)).getCode());
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.delete(1, request)).getCode());
        }
        verifyNoInteractions(mapper, phase5);
    }

    @Test
    void adminCreatesEventAndAuditWithoutClientId() {
        when(mapper.create(anyMap())).thenAnswer(call -> {
            Map<String, Object> row = call.getArgument(0);
            assertFalse(row.containsKey("id"));
            assertFalse(row.containsKey("createdBy"));
            row.put("id", 7);
            return 1;
        });
        when(mapper.registrationDetails(7)).thenReturn(registrationFields());
        Map<String, Object> body = event();
        body.put("id", 99);
        body.put("createdBy", 99);
        MockHttpServletRequest request = request("ADMIN");
        assertEquals("200", controller.add(body, request).getCode());
        verify(phase5).audit(request, "EVENT_CREATE", "community_event", 7, null);
    }

    @Test
    void rejectsMissingAndOversizedFields() {
        Map<String, Object> body = event();
        body.put("title", " ");
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        body.put("title", "x".repeat(181));
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void rejectsInvalidOrReversedDates() {
        Map<String, Object> body = event();
        body.put("endTime", "2027-01-15 10:00:00");
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        body.put("endTime", "2027-02-30 11:00:00");
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void rejectsInvalidStatusAndPagination() {
        Map<String, Object> body = event();
        body.put("status", "PRIVATE");
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        assertEquals("400", assertThrows(CustomException.class, () -> events.listPublic("", 1, 51)).getCode());
        assertEquals("400", assertThrows(CustomException.class, () -> events.listAdmin("PRIVATE", "", 1, 10)).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void updateUsesPathIdAndRecordsAudit() {
        when(mapper.lockById(3)).thenReturn(3);
        when(mapper.registrationDetails(3)).thenReturn(registrationFields());
        Map<String, Object> body = event();
        body.put("id", 9);
        body.put("status", "PUBLISHED");
        MockHttpServletRequest request = request("ADMIN");
        assertEquals("200", controller.update(3, body, request).getCode());
        verify(mapper).update(argThat(row -> Integer.valueOf(3).equals(row.get("id"))
                && "PUBLISHED".equals(row.get("status"))));
        verify(phase5).audit(request, "EVENT_UPDATE", "community_event", 3, null);
    }

    @Test
    void missingEventCannotBeUpdatedOrDeleted() {
        when(mapper.lockById(8)).thenReturn(null);
        assertEquals("404", assertThrows(CustomException.class, () -> events.update(8, event())).getCode());
        assertEquals("404", assertThrows(CustomException.class, () -> events.delete(8)).getCode());
        verify(mapper, never()).update(anyMap());
        verify(mapper, never()).delete(anyInt());
    }

    @Test
    void adminDeletesEventAndRecordsAudit() {
        when(mapper.lockById(3)).thenReturn(3);
        MockHttpServletRequest request = request("ADMIN");
        assertEquals("200", controller.delete(3, request).getCode());
        verify(mapper).delete(3);
        verify(phase5).audit(request, "EVENT_DELETE", "community_event", 3, null);
    }
}
