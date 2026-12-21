package com.example;

import com.example.controller.EventAnalyticsController;
import com.example.exception.CustomException;
import com.example.mapper.CommunityEventMapper;
import com.example.mapper.EventAnalyticsMapper;
import com.example.mapper.EventAttendanceMapper;
import com.example.mapper.EventLogisticsMapper;
import com.example.service.EventAnalyticsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

class EventAnalyticsTest {

    private EventAnalyticsMapper mapper;
    private CommunityEventMapper events;
    private EventLogisticsMapper logistics;
    private EventAnalyticsService analytics;
    private EventAnalyticsController controller;

    @BeforeEach
    void setUp() {
        mapper = mock(EventAnalyticsMapper.class);
        events = mock(CommunityEventMapper.class);
        logistics = mock(EventLogisticsMapper.class);
        analytics = new EventAnalyticsService();
        ReflectionTestUtils.setField(analytics, "mapper", mapper);
        ReflectionTestUtils.setField(analytics, "eventMapper", events);
        ReflectionTestUtils.setField(analytics, "logisticsMapper", logistics);
        EventAttendanceMapper attendance = mock(EventAttendanceMapper.class);
        when(attendance.schemaColumns()).thenReturn(6);
        ReflectionTestUtils.setField(analytics, "attendanceMapper", attendance);
        controller = new EventAnalyticsController();
        ReflectionTestUtils.setField(controller, "analytics", analytics);
        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(logistics.schemaColumnCount()).thenReturn(14);
    }

    private Map<String, Object> counts(long registered, long capacity) {
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("capacity", capacity);
        counts.put("registeredCount", registered);
        counts.put("cancelledCount", 0L);
        counts.put("checkedInCount", 0L);
        counts.put("committeeCount", 0L);
        counts.put("taskCount", 0L);
        counts.put("pendingCount", 0L);
        counts.put("inProgressCount", 0L);
        counts.put("completedCount", 0L);
        return counts;
    }

    private Map<String, Object> summary(long total, long registered, long capacity) {
        Map<String, Object> row = counts(registered, capacity);
        row.put("totalEvents", total);
        row.put("publishedEvents", total);
        row.put("draftEvents", 0L);
        row.put("cancelledEvents", 0L);
        return row;
    }

    private MockHttpServletRequest request(String role, int id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", role);
        request.setAttribute("authenticatedId", id);
        return request;
    }

    @Test
    void adminGetsTotalsForAllMatchingEventsNotJustThePage() {
        Map<String, Object> totals = summary(12, 18, 80);
        Map<String, Object> row = counts(1, 5);
        when(mapper.summary(anyMap())).thenReturn(totals);
        when(mapper.list(anyMap())).thenReturn(List.of(row));

        Map<String, Object> result = analytics.overview(true, 2, "", "", "", "", 2, 10);

        assertEquals(12L, result.get("total"));
        assertEquals(totals, result.get("summary"));
        assertEquals(List.of(row), result.get("list"));
        verify(mapper).summary(argThat(filters -> Boolean.TRUE.equals(filters.get("admin"))
                && Long.valueOf(10).equals(filters.get("offset"))));
        verify(mapper).list(argThat(filters -> Integer.valueOf(10).equals(filters.get("limit"))
                && Long.valueOf(10).equals(filters.get("offset"))));
    }

    @Test
    void staffScopeComesFromAuthenticatedIdentity() {
        when(mapper.summary(anyMap())).thenReturn(summary(0, 0, 0));

        assertEquals("200", controller.overview("", "", "", "", 1, 10,
                request("STAFF", 7)).getCode());

        verify(mapper).summary(argThat(filters -> Boolean.FALSE.equals(filters.get("admin"))
                && Integer.valueOf(7).equals(filters.get("viewerId"))));
        verify(mapper, never()).list(anyMap());
    }

    @Test
    void communityUsersAndUnauthenticatedRequestsAreDenied() {
        assertEquals("403", assertThrows(CustomException.class, () -> controller.overview(
                "", "", "", "", 1, 10, request("USER", 7))).getCode());
        assertEquals("403", assertThrows(CustomException.class, () -> controller.overview(
                "", "", "", "", 1, 10, new MockHttpServletRequest())).getCode());
        assertEquals("403", assertThrows(CustomException.class, () -> controller.overview(
                "", "", "", "", 1, 10, request("ADMIN", 0))).getCode());
        verifyNoInteractions(mapper, events, logistics);
    }

    @Test
    void filtersUseInclusiveMalaysiaStartDatesAndTheSameScopeForTotalsAndRows() {
        when(mapper.summary(anyMap())).thenReturn(summary(1, 2, 5));
        when(mapper.list(anyMap())).thenReturn(List.of(counts(2, 5)));

        analytics.overview(false, 7, " Hall ", "PUBLISHED", "2027-01-01", "2027-01-31", 1, 10);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(mapper).summary(captor.capture());
        Map<String, Object> filters = captor.getValue();
        assertEquals("Hall", filters.get("keyword"));
        assertEquals("PUBLISHED", filters.get("status"));
        assertEquals("2027-01-01 00:00:00", filters.get("fromTime"));
        assertEquals("2027-01-31 23:59:59", filters.get("toTime"));
        assertEquals(false, filters.get("admin"));
        assertEquals(7, filters.get("viewerId"));
        verify(mapper).list(eq(filters));
    }

    @Test
    void emptyDashboardReturnsZeroCountsAndNoRows() {
        Map<String, Object> zero = summary(0, 0, 0);
        when(mapper.summary(anyMap())).thenReturn(zero);
        Map<String, Object> result = analytics.overview(true, 2, "", "", "", "", 1, 10);
        assertEquals(0L, result.get("total"));
        assertEquals(zero, result.get("summary"));
        assertEquals(List.of(), result.get("list"));
        verify(mapper, never()).list(anyMap());
    }

    @Test
    void invalidFiltersAreRejectedBeforeQueryingTheDatabase() {
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "INVALID", "", "", 1, 10)).getCode());
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "2027-02-29", "", 1, 10)).getCode());
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "2027-02-01", "2027-01-01", 1, 10)).getCode());
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "x".repeat(121), "", "", "", 1, 10)).getCode());
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 1, 51)).getCode());
        assertEquals("400", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 0, 10)).getCode());
        verifyNoInteractions(mapper, events, logistics);
    }

    @Test
    void missingRegistrationOrLogisticsSchemaReturnsHelpfulError() {
        when(events.registrationSchemaColumnCount()).thenReturn(7);
        CustomException registrationError = assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 1, 10));
        assertEquals("503", registrationError.getCode());
        assertEquals("Event registration database has not been initialized", registrationError.getMsg());

        when(events.registrationSchemaColumnCount()).thenReturn(8);
        when(logistics.schemaColumnCount()).thenReturn(13);
        CustomException logisticsError = assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 1, 10));
        assertEquals("503", logisticsError.getCode());
        assertEquals("Event logistics database has not been initialized", logisticsError.getMsg());
        verifyNoInteractions(mapper);
    }

    @Test
    void incompleteCountingDataIsNotSilentlyDisplayedAsZero() {
        when(mapper.summary(anyMap())).thenReturn(Map.of("totalEvents", 1L));
        assertEquals("500", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 1, 10)).getCode());

        when(mapper.summary(anyMap())).thenReturn(summary(1, 1, 4));
        when(mapper.list(anyMap())).thenReturn(List.of(Map.of("id", 1)));
        assertEquals("500", assertThrows(CustomException.class,
                () -> analytics.overview(true, 2, "", "", "", "", 1, 10)).getCode());
    }
}
