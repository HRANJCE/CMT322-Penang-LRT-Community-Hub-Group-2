package com.example;

import com.example.controller.EventAttendanceController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventAttendanceMapper;
import com.example.service.CommunityEventService;
import com.example.service.EventAttendanceService;
import com.example.service.Phase5Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EventAttendanceTest {
    private static final String TOKEN = "a".repeat(64);
    private static final String CODE = EventAttendanceService.PREFIX + TOKEN;
    private EventAttendanceMapper mapper;
    private CommunityEventMapper eventMapper;
    private EventAttendanceService service;
    private EventAttendanceController controller;
    private Phase5Service audit;
    private Map<String,Object> event;

    @BeforeEach void setup() {
        mapper = mock(EventAttendanceMapper.class);
        when(mapper.schemaColumns()).thenReturn(6);
        eventMapper = mock(CommunityEventMapper.class);
        when(eventMapper.registrationSchemaColumnCount()).thenReturn(8);
        when(eventMapper.lockById(5)).thenReturn(5);
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"));
        event = new HashMap<>(Map.of("status","PUBLISHED","title","Briefing","venue","Hall",
                "startTime",now.minusHours(1).toString(),"endTime",now.plusHours(1).toString()));
        when(eventMapper.registrationDetails(5)).thenReturn(event);
        CommunityEventService events = new CommunityEventService();
        ReflectionTestUtils.setField(events,"mapper",eventMapper);
        service = new EventAttendanceService();
        ReflectionTestUtils.setField(service,"events",events);
        ReflectionTestUtils.setField(service,"eventMapper",eventMapper);
        ReflectionTestUtils.setField(service,"mapper",mapper);
        controller = new EventAttendanceController();
        ReflectionTestUtils.setField(controller,"attendance",service);
        audit = mock(Phase5Service.class);
        ReflectionTestUtils.setField(controller,"phase5",audit);
    }

    @Test void passIsGeneratedOnceAndContainsNoIdentity() {
        when(mapper.activeRegistration(5,7)).thenReturn(12);
        when(mapper.receipt(12)).thenReturn(Map.of("registrationId",12));
        Map<String,Object> first = service.issue(5,7);
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mapper).insertPass(eq(12),token.capture());
        assertTrue(token.getValue().matches("[0-9a-f]{64}"));
        assertEquals(EventAttendanceService.PREFIX+token.getValue(),first.get("passCode"));
        when(mapper.existingToken(12)).thenReturn(token.getValue());
        assertEquals(first.get("passCode"),service.issue(5,7).get("passCode"));
        when(mapper.receipt(12)).thenReturn(Map.of("checkedInAt","2026-12-22 10:00:00"));
        Map<String,Object> checked = service.issue(5,7);
        assertEquals(first.get("passCode"),checked.get("passCode"));
        assertNotNull(checked.get("checkedInAt"));
        verify(mapper,times(1)).insertPass(anyInt(),anyString());
        assertThrows(CustomException.class,()->service.issue(5,8));
        assertThrows(CustomException.class,()->controller.pass(5,request("STAFF",4),new MockHttpServletResponse()));
    }

    @Test void duplicateCheckInReturnsOriginalReceiptAndAuditsOnce() {
        when(mapper.assigned(5,4)).thenReturn(1);
        when(mapper.match(5,TOKEN)).thenReturn(12);
        when(mapper.checkIn(12,"STAFF",4)).thenReturn(1,0);
        Map<String,Object> receipt = Map.of("registrationId",12,"checkedInAt","2026-12-22 10:00:00","checkedInBy",4);
        when(mapper.receipt(12)).thenReturn(receipt);
        var req = request("STAFF",4);
        var first = (Map<?,?>)controller.scan(5,Map.of("passCode",CODE),req).getData();
        var second = (Map<?,?>)controller.scan(5,Map.of("passCode",CODE),req).getData();
        assertEquals(false,first.get("alreadyCheckedIn"));
        assertEquals(true,second.get("alreadyCheckedIn"));
        assertEquals(first.get("checkedInAt"),second.get("checkedInAt"));
        verify(audit,times(1)).audit(eq(req),eq("EVENT_CHECK_IN"),eq("community_event"),eq(5),eq("registrationId=12"));
        assertFalse(first.containsKey("passCode"));
    }

    @Test void rejectsUnauthorizedWrongEventMalformedAndClosed() {
        assertEquals("403",assertThrows(CustomException.class,()->service.scan(5,CODE,"USER",7)).getCode());
        assertEquals("403",assertThrows(CustomException.class,()->service.scan(5,CODE,"STAFF",4)).getCode());
        assertEquals("403",assertThrows(CustomException.class,()->service.scan(5,CODE,"ADMIN",2)).getCode());
        when(mapper.assigned(5,4)).thenReturn(1);
        assertEquals("400",assertThrows(CustomException.class,()->service.scan(5,"https://example.invalid","STAFF",4)).getCode());
        assertEquals("404",assertThrows(CustomException.class,()->service.scan(5,CODE,"STAFF",4)).getCode());
        event.put("status","CANCELLED");
        assertEquals("409",assertThrows(CustomException.class,()->service.scan(5,CODE,"STAFF",4)).getCode());
        event.put("status","PUBLISHED");
        event.put("startTime",LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur")).plusDays(1).toString());
        assertEquals("409",assertThrows(CustomException.class,()->service.scan(5,CODE,"STAFF",4)).getCode());
        event.put("startTime","2000-01-01T00:00:00");
        event.put("endTime","2000-01-02T00:00:00");
        assertEquals("409",assertThrows(CustomException.class,()->service.scan(5,CODE,"STAFF",4)).getCode());
        verify(mapper,never()).checkIn(anyInt(),anyString(),anyInt());
    }

    @Test void rosterIsRestrictedAndCountsAreSeparate() {
        assertThrows(CustomException.class,()->service.roster(5,"USER",7,1,10));
        assertThrows(CustomException.class,()->service.roster(5,"STAFF",4,1,10));
        when(mapper.assigned(5,4)).thenReturn(1);
        when(mapper.counts(5)).thenReturn(Map.of("total",3,"registeredCount",2,"checkedInCount",1,"cancelledCount",1));
        when(mapper.roster(5,10,0)).thenReturn(List.of(Map.of("registrationId",12)));
        var result = service.roster(5,"STAFF",4,1,10);
        assertEquals(1,((Map<?,?>)result.get("summary")).get("checkedInCount"));
        assertEquals(2,((Map<?,?>)result.get("summary")).get("registeredCount"));
        verify(mapper).roster(5,10,0);
    }

    private MockHttpServletRequest request(String role,int id) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute("authenticatedRole",role);
        req.setAttribute("authenticatedId",id);
        return req;
    }
}
