package com.example;

import com.example.controller.EventRegistrationController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventRegistrationMapper;
import com.example.mapper.EventAttendanceMapper;
import com.example.service.EventAttendanceService;
import com.example.service.CommunityEventService;
import com.example.service.EventRegistrationService;
import com.example.service.Phase5Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EventRegistrationTest {

    private EventRegistrationMapper mapper;
    private CommunityEventMapper eventMapper;
    private CommunityEventService events;
    private EventRegistrationService registrations;
    private EventRegistrationController controller;

    @BeforeEach
    void setUp() {
        mapper = mock(EventRegistrationMapper.class);
        eventMapper = mock(CommunityEventMapper.class);
        when(eventMapper.registrationSchemaColumnCount()).thenReturn(8);
        events = new CommunityEventService();
        ReflectionTestUtils.setField(events, "mapper", eventMapper);
        registrations = new EventRegistrationService();
        ReflectionTestUtils.setField(registrations, "events", events);
        ReflectionTestUtils.setField(registrations, "eventMapper", eventMapper);
        ReflectionTestUtils.setField(registrations, "mapper", mapper);
        ReflectionTestUtils.setField(registrations, "attendanceMapper", mock(EventAttendanceMapper.class));
        ReflectionTestUtils.setField(registrations, "attendance", mock(EventAttendanceService.class));
        controller = new EventRegistrationController();
        ReflectionTestUtils.setField(controller, "registrations", registrations);
        ReflectionTestUtils.setField(controller, "phase5", mock(Phase5Service.class));
        when(eventMapper.lockById(4)).thenReturn(4);
        when(eventMapper.registrationDetails(4)).thenReturn(published(2, 0));
    }

    private Map<String, Object> published(int capacity, int count) {
        return new HashMap<>(Map.of("status", "PUBLISHED", "capacity", capacity,
                "registeredCount", count, "registrationOpen", 1, "registrationDeadline", "2099-01-01 10:00:00",
                "startTime", "2099-01-02 10:00:00"));
    }

    private Map<String, Object> event(int capacity) {
        return new HashMap<>(Map.of("title", "Briefing", "venue", "Hall", "description", "Details",
                "status", "PUBLISHED", "startTime", "2099-01-02 10:00:00", "endTime", "2099-01-02 11:00:00",
                "registrationDeadline", "2099-01-01 10:00:00", "capacity", capacity));
    }

    private MockHttpServletRequest request(String role, int id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", role);
        request.setAttribute("authenticatedId", id);
        return request;
    }

    @Test
    void registrationLocksEventAndUsesAuthenticatedUser() {
        MockHttpServletRequest request = request("USER", 27);
        request.setParameter("userId", "99");
        assertEquals("200", controller.register(4, request).getCode());
        InOrder order = inOrder(eventMapper, mapper);
        order.verify(eventMapper).lockById(4);
        order.verify(eventMapper).registrationDetails(4);
        order.verify(mapper).status(4, 27);
        order.verify(mapper).create(4, 27);
    }

    @Test
    void duplicateAndFullEventsRejectRegistration() {
        when(mapper.status(4, 27)).thenReturn("REGISTERED");
        assertEquals("409", assertThrows(CustomException.class, () -> registrations.register(4, 27)).getCode());
        when(eventMapper.registrationDetails(4)).thenReturn(published(2, 2));
        assertEquals("409", assertThrows(CustomException.class, () -> registrations.register(4, 28)).getCode());
        verify(mapper, never()).create(anyInt(), anyInt());
        verify(mapper, never()).reactivate(anyInt(), anyInt());
    }

    @Test
    void rejectsClosedUnpublishedAndDisabledEvents() {
        Map<String, Object> row = published(2, 0);
        row.put("registrationDeadline", "2000-01-01 10:00:00");
        when(eventMapper.registrationDetails(4)).thenReturn(row);
        assertEquals("409", assertThrows(CustomException.class, () -> registrations.register(4, 27)).getCode());
        row = published(0, 0);
        when(eventMapper.registrationDetails(4)).thenReturn(row);
        assertEquals("409", assertThrows(CustomException.class, () -> registrations.register(4, 27)).getCode());
        for (String status : List.of("DRAFT", "CANCELLED")) {
            row.put("status", status);
            assertEquals("404", assertThrows(CustomException.class, () -> registrations.register(4, 27)).getCode());
        }
        verify(mapper, never()).create(anyInt(), anyInt());
    }

    @Test
    void cancellationReleasesSeatAndReregistrationReusesRecord() {
        when(mapper.cancel(4, 27)).thenReturn(1);
        assertEquals("200", controller.cancel(4, request("USER", 27)).getCode());
        when(mapper.status(4, 27)).thenReturn("CANCELLED");
        registrations.register(4, 27);
        verify(mapper).cancel(4, 27);
        verify(mapper).reactivate(4, 27);
        verify(mapper, never()).create(anyInt(), anyInt());
    }

    @Test
    void cannotCancelAnotherUsersRegistrationOrAfterStart() {
        assertEquals("404", assertThrows(CustomException.class,
                () -> controller.cancel(4, request("USER", 99))).getCode());
        Map<String, Object> row = published(2, 1);
        row.put("startTime", "2000-01-02 10:00:00");
        when(eventMapper.registrationDetails(4)).thenReturn(row);
        assertEquals("409", assertThrows(CustomException.class, () -> registrations.cancel(4, 27)).getCode());
        verify(mapper, never()).cancel(4, 27);
    }

    @Test
    void userHistoryAndAdminRosterAreRoleRestricted() {
        assertEquals("200", controller.mine(1, 10, request("USER", 27)).getCode());
        verify(mapper).mine(27, 10, 0L);
        assertEquals("200", controller.roster(4, 1, 10, request("ADMIN", 1)).getCode());
        verify(mapper).roster(4, 10, 0L);
        for (String role : List.of("ADMIN", "STAFF", "")) {
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.mine(1, 10, request(role, 27))).getCode());
            assertEquals("403", assertThrows(CustomException.class,
                    () -> controller.register(4, request(role, 27))).getCode());
        }
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.roster(4, 1, 10, request("USER", 27))).getCode());
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.roster(4, 1, 10, request("STAFF", 27))).getCode());
        assertEquals("400", assertThrows(CustomException.class, () -> registrations.mine(27, 1, 51)).getCode());
    }

    @Test
    void personalStatusUsesAuthenticatedOwnerAndBoundsBatch() {
        var rows = List.<Map<String,Object>>of(Map.of("eventId", 4, "registrationStatus", "REGISTERED"));
        when(mapper.personalStatus(27,List.of(4,5))).thenReturn(rows);
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        var req = request("USER",27);
        req.setParameter("userId","99");
        assertEquals(rows,controller.status(List.of(4,5,4),req,response).getData());
        assertEquals("no-store",response.getHeader("Cache-Control"));
        verify(mapper).personalStatus(27,List.of(4,5));
        verify(mapper,never()).personalStatus(eq(99),anyList());
        assertEquals("403",assertThrows(CustomException.class,()->controller.status(List.of(4),request("STAFF",4),response)).getCode());
        assertEquals("400",assertThrows(CustomException.class,()->registrations.status(27,List.of())).getCode());
        assertEquals("400",assertThrows(CustomException.class,()->registrations.status(27,List.of(-1))).getCode());
        assertEquals("400",assertThrows(CustomException.class,()->registrations.status(27,java.util.Collections.nCopies(51,4))).getCode());
    }

    @Test
    void personalStatusMapperBindsIdsAsParameters() {
        var config = new org.apache.ibatis.session.Configuration();
        config.addMapper(EventRegistrationMapper.class);
        var sql = config.getMappedStatement(EventRegistrationMapper.class.getName()+".personalStatus")
                .getBoundSql(Map.of("userId",27,"eventIds",List.of(4,5)));
        assertTrue(sql.getSql().contains("r.user_id=?"));
        assertEquals(3,sql.getParameterMappings().size());
        assertFalse(sql.getSql().contains("pass_token"));
    }

    @Test
    void eventCapacityAndDeadlineAreValidated() {
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(event(-1))).getCode());
        Map<String, Object> body = event(2);
        body.put("registrationDeadline", "2099-01-03 10:00:00");
        assertEquals("400", assertThrows(CustomException.class, () -> events.add(body)).getCode());
        verify(eventMapper, never()).create(anyMap());
    }

    @Test
    void capacityOneIsSavedAndReturned() {
        when(eventMapper.create(anyMap())).thenAnswer(call -> {
            Map<String, Object> row = call.getArgument(0);
            assertEquals(1, row.get("capacity"));
            assertEquals("2099-01-01 10:00:00", row.get("registrationDeadline"));
            row.put("id", 4);
            return 1;
        });
        Map<String, Object> saved = published(1, 0);
        when(eventMapper.registrationDetails(4)).thenReturn(saved);
        assertEquals(4, events.add(event(1)));
        when(eventMapper.list("PUBLISHED", "", 10, 0L)).thenReturn(List.of(saved));
        Map<String, Object> response = events.listPublic("", 1, 10);
        assertEquals(3, response.get("registrationVersion"));
        assertEquals(List.of(saved), response.get("list"));
        events.update(4, event(1));
        verify(eventMapper).update(argThat(row -> Integer.valueOf(1).equals(row.get("capacity"))));
    }

    @Test
    void incompleteRegistrationDataCannotBeReportedAsSuccess() {
        when(eventMapper.list("PUBLISHED", "", 10, 0L)).thenReturn(List.of(Map.of("id", 4)));
        assertEquals("500", assertThrows(CustomException.class,
                () -> events.listPublic("", 1, 10)).getCode());
        when(eventMapper.registrationDetails(4)).thenReturn(published(0, 0));
        assertEquals("500", assertThrows(CustomException.class,
                () -> events.update(4, event(1))).getCode());
    }

    @Test
    void missingRegistrationTableReturnsMigrationMessage() {
        when(eventMapper.registrationSchemaColumnCount()).thenReturn(2);
        CustomException listError = assertThrows(CustomException.class,
                () -> events.listAdmin("", "", 1, 10));
        assertEquals("503", listError.getCode());
        assertEquals("Event registration database has not been initialized", listError.getMsg());
        assertEquals("503", assertThrows(CustomException.class, () -> events.add(event(1))).getCode());
        assertEquals("503", assertThrows(CustomException.class, () -> registrations.register(4, 27)).getCode());
        assertEquals("503", assertThrows(CustomException.class, () -> registrations.mine(27, 1, 10)).getCode());
        verify(eventMapper, never()).list(anyString(), anyString(), anyInt(), anyLong());
        verify(eventMapper, never()).create(anyMap());
        verify(mapper, never()).create(anyInt(), anyInt());
    }

    @Test
    void registeredEventsCannotLoseSeatsOrBeDeleted() {
        when(eventMapper.activeCount(4)).thenReturn(2);
        assertEquals("409", assertThrows(CustomException.class, () -> events.update(4, event(1))).getCode());
        Map<String, Object> body = event(3);
        body.put("status", "DRAFT");
        assertEquals("409", assertThrows(CustomException.class, () -> events.update(4, body)).getCode());
        when(eventMapper.registrationCount(4)).thenReturn(1);
        assertEquals("409", assertThrows(CustomException.class, () -> events.delete(4)).getCode());
        verify(eventMapper, never()).update(anyMap());
        verify(eventMapper, never()).delete(anyInt());
    }
}
