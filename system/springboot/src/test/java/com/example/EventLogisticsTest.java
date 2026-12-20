package com.example;

import com.example.controller.EventLogisticsController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventLogisticsMapper;
import com.example.service.CommunityEventService;
import com.example.service.EventLogisticsService;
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

class EventLogisticsTest {

    private EventLogisticsMapper mapper;
    private EventLogisticsService logistics;
    private EventLogisticsController controller;
    private Phase5Service phase5;

    @BeforeEach
    void setUp() {
        mapper = mock(EventLogisticsMapper.class);
        logistics = new EventLogisticsService();
        ReflectionTestUtils.setField(logistics, "mapper", mapper);
        controller = new EventLogisticsController();
        phase5 = mock(Phase5Service.class);
        ReflectionTestUtils.setField(controller, "logistics", logistics);
        ReflectionTestUtils.setField(controller, "phase5", phase5);
        when(mapper.schemaColumnCount()).thenReturn(14);
        when(mapper.lockEvent(4)).thenReturn(4);
        when(mapper.event(4)).thenReturn(Map.of("id", 4, "title", "Briefing"));
    }

    private MockHttpServletRequest request(String role, int id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", role);
        request.setAttribute("authenticatedId", id);
        return request;
    }

    private Map<String, Object> task() {
        return new HashMap<>(Map.of("staffId", 7, "title", "Prepare venue",
                "description", "Arrange seating", "category", "VENUE",
                "dueTime", "2099-01-01 09:30:00"));
    }

    @Test
    void communityUsersCannotAccessTheLogisticsBoard() {
        MockHttpServletRequest request = request("USER", 7);
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.events("", 1, 10, request)).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.board(4, "", 1, 10, request)).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.updateStatus(4, 3, Map.of("status", "COMPLETED"), request)).getCode());
        verifyNoInteractions(mapper, phase5);
    }

    @Test
    void staffCannotManageCommitteeOrCreateTasks() {
        MockHttpServletRequest request = request("STAFF", 7);
        assertEquals("403", assertThrows(CustomException.class, () -> controller.staffOptions(request)).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.addMember(4, 7, Map.of("duty", "Coordinator"), request)).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.addTask(4, task(), request)).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.removeTask(4, 3, request)).getCode());
        verifyNoInteractions(mapper, phase5);
    }

    @Test
    void adminAddsStaffMemberAndRecordsAudit() {
        when(mapper.staffCount(7)).thenReturn(1);
        MockHttpServletRequest request = request("ADMIN", 2);
        assertEquals("200", controller.addMember(4, 7, Map.of("duty", " Venue coordinator "), request).getCode());
        verify(mapper).addMember(4, 7, "Venue coordinator");
        verify(phase5).audit(request, "EVENT_COMMITTEE_ADD", "community_event", 4, "staffId=7");
    }

    @Test
    void duplicateMembersAndNonStaffAreRejected() {
        assertEquals("400", assertThrows(CustomException.class,
                () -> logistics.addMember(4, 7, Map.of("duty", "Coordinator"))).getCode());
        when(mapper.staffCount(7)).thenReturn(1);
        when(mapper.memberCount(4, 7)).thenReturn(1);
        assertEquals("409", assertThrows(CustomException.class,
                () -> logistics.addMember(4, 7, Map.of("duty", "Coordinator"))).getCode());
        verify(mapper, never()).addMember(anyInt(), anyInt(), anyString());
    }

    @Test
    void committeeMemberWithTasksCannotBeRemoved() {
        when(mapper.memberCount(4, 7)).thenReturn(1);
        when(mapper.memberTaskCount(4, 7)).thenReturn(2);
        assertEquals("409", assertThrows(CustomException.class,
                () -> logistics.removeMember(4, 7)).getCode());
        verify(mapper, never()).removeMember(anyInt(), anyInt());
    }

    @Test
    void taskCanOnlyBeAssignedToMemberOfTheSelectedEvent() {
        assertEquals("400", assertThrows(CustomException.class, () -> logistics.addTask(4, task())).getCode());
        when(mapper.memberCount(4, 7)).thenReturn(1);
        when(mapper.addTask(anyMap())).thenAnswer(call -> {
            Map<String, Object> body = call.getArgument(0);
            assertEquals(4, body.get("eventId"));
            assertEquals(7, body.get("staffId"));
            assertFalse(body.containsKey("status"));
            body.put("id", 9);
            return 1;
        });
        assertEquals(9, logistics.addTask(4, task()));
    }

    @Test
    void staffBoardIsRestrictedToOwnTasksAndAssignedEvents() {
        MockHttpServletRequest request = request("STAFF", 7);
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.board(4, "", 1, 10, request)).getCode());
        when(mapper.memberCount(4, 7)).thenReturn(1);
        when(mapper.taskCounts(4, false, 7)).thenReturn(List.of(Map.of("status", "COMPLETED", "total", 2L)));
        assertEquals("200", controller.events("", 1, 10, request).getCode());
        Map<?, ?> board = (Map<?, ?>) controller.board(4, "", 1, 10, request).getData();
        assertEquals(Map.of("PENDING", 0L, "IN_PROGRESS", 0L, "COMPLETED", 2L), board.get("counts"));
        verify(mapper).events("", false, 7, 10, 0L);
        verify(mapper).members(4, false, 7);
        verify(mapper).tasks(4, false, 7, "", 10, 0L);
    }

    @Test
    void onlyAssignedStaffCanChangeTaskStatus() {
        when(mapper.memberCount(4, 7)).thenReturn(1);
        when(mapper.task(4, 9)).thenReturn(Map.of("id", 9, "staffId", 8, "status", "PENDING"));
        MockHttpServletRequest request = request("STAFF", 7);
        request.setParameter("staffId", "8");
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.updateStatus(4, 9, Map.of("status", "COMPLETED"), request)).getCode());
        verify(mapper, never()).updateStatus(anyInt(), anyInt(), anyString(), anyBoolean(), anyInt());
        when(mapper.task(4, 9)).thenReturn(Map.of("id", 9, "staffId", 7, "status", "PENDING"));
        assertEquals("200", controller.updateStatus(4, 9, Map.of("status", "IN_PROGRESS"), request).getCode());
        verify(mapper).updateStatus(4, 9, "IN_PROGRESS", false, 7);
        verify(phase5).audit(request, "EVENT_TASK_STATUS", "event_task", 9, "eventId=4, status=IN_PROGRESS");
    }

    @Test
    void invalidTaskDetailsAndUninitializedSchemaFailClearly() {
        Map<String, Object> body = task();
        body.put("category", "BAD");
        assertEquals("400", assertThrows(CustomException.class, () -> logistics.addTask(4, body)).getCode());
        body.put("category", "VENUE");
        body.put("dueTime", "2099-02-30 10:00:00");
        assertEquals("400", assertThrows(CustomException.class, () -> logistics.addTask(4, body)).getCode());
        when(mapper.schemaColumnCount()).thenReturn(4);
        CustomException error = assertThrows(CustomException.class, () -> logistics.events(true, 2, "", 1, 10));
        assertEquals("503", error.getCode());
        assertEquals("Event logistics database has not been initialized", error.getMsg());
        verify(mapper, never()).addTask(anyMap());
        verify(mapper, never()).countEvents(anyString(), anyBoolean(), anyInt());
    }

    @Test
    void eventWithCommitteeCannotBeDeleted() {
        CommunityEventMapper eventMapper = mock(CommunityEventMapper.class);
        CommunityEventService events = new CommunityEventService();
        ReflectionTestUtils.setField(events, "mapper", eventMapper);
        when(eventMapper.registrationSchemaColumnCount()).thenReturn(8);
        when(eventMapper.lockById(4)).thenReturn(4);
        when(eventMapper.committeeTableCount()).thenReturn(1);
        when(eventMapper.committeeMemberCount(4)).thenReturn(1);
        assertEquals("409", assertThrows(CustomException.class, () -> events.delete(4)).getCode());
        verify(eventMapper, never()).delete(anyInt());
    }
}
