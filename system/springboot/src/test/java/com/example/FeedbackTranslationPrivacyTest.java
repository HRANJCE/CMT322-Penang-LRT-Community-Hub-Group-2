package com.example;

import com.example.controller.IndexFeedbackTranslationController;
import com.example.controller.StationController;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.mapper.StationFeedbackMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FeedbackTranslationPrivacyTest {

    @Test
    void ownerFeedbackReturnsNoExternalTranslationOrHistory() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        when(mapper.translationSource(1)).thenReturn(Map.of("userId", 7, "description", "Private text"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 7);
        Map<?, ?> result = (Map<?, ?>) controller.cases("1", "zh", true, request).getData();
        Map<?, ?> record = (Map<?, ?>) result.get("1");
        assertEquals(Map.of(), record.get("fields"));
        assertEquals(Map.of(), record.get("history"));
        assertEquals(true, record.get("privacyProtected"));
        verify(mapper, never()).history(anyInt());
    }

    @Test
    void nonOwnerStillCannotAccessFeedback() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        when(mapper.translationSource(1)).thenReturn(Map.of("userId", 7));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 8);
        assertEquals("403", assertThrows(CustomException.class,
                () -> controller.cases("1", "zh", false, request)).getCode());
    }

    @Test
    void approvedMapPinsDoNotReturnExternalTranslations() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapMapper mapper = mock(FeedbackMapMapper.class);
        ReflectionTestUtils.setField(controller, "mapPins", mapper);
        when(mapper.publicPinById(1)).thenReturn(Map.of("title", "Resident text"));
        when(mapper.publicPinById(2)).thenReturn(null);
        assertEquals(Map.of("1", Map.of()), controller.pins("1,2", "zh").getData());
    }

    @Test
    void stationTitleRemainsOriginalWhenLocaleChanges() {
        StationController controller = new StationController();
        StationFeedbackMapper mapper = mock(StationFeedbackMapper.class);
        ReflectionTestUtils.setField(controller, "stationFeedback", mapper);
        Map<String, Object> report = new LinkedHashMap<>(Map.of("id", 1, "title", "Resident text", "contentLang", "en"));
        when(mapper.publicCases("A01")).thenReturn(List.of(report));
        controller.overview("A01", "zh");
        assertEquals("Resident text", report.get("displayTitle"));
        assertEquals(true, report.get("privacyProtected"));
        assertFalse(report.containsKey("title"));
    }
}
