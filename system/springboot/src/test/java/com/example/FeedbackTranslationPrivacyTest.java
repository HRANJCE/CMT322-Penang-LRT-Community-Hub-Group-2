package com.example;

import com.example.controller.IndexFeedbackTranslationController;
import com.example.controller.StationController;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.mapper.StationFeedbackMapper;
import com.example.service.IndexTranslateService;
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
    void approvedMapPinsTranslateOnlyScreenedPublicFields() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapMapper mapper = mock(FeedbackMapMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        ReflectionTestUtils.setField(controller, "mapPins", mapper);
        ReflectionTestUtils.setField(controller, "translator", translator);
        when(mapper.publicPinById(1)).thenReturn(Map.of("title", "Road closure", "location", "Call +60 12-345 6789"));
        when(mapper.publicPinById(2)).thenReturn(null);
        when(translator.translate(Map.of("1_title", "Road closure"), "en", "zh"))
                .thenReturn(Map.of("1_title", "道路封闭"));

        assertEquals(Map.of("1", Map.of("title", "道路封闭")), controller.pins("1,2", "zh").getData());
        verify(translator).translate(Map.of("1_title", "Road closure"), "en", "zh");
        verifyNoMoreInteractions(translator);
    }

    @Test
    void approvedStationTitleIsTranslatedButSensitiveTitleStaysOriginal() {
        StationController controller = new StationController();
        StationFeedbackMapper mapper = mock(StationFeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        ReflectionTestUtils.setField(controller, "stationFeedback", mapper);
        ReflectionTestUtils.setField(controller, "translator", translator);
        Map<String, Object> report = new LinkedHashMap<>(Map.of("id", 1, "title", "Road closure", "contentLang", "en"));
        Map<String, Object> sensitive = new LinkedHashMap<>(Map.of("id", 2, "title", "Contact person@example.test", "contentLang", "en"));
        when(mapper.publicCases("A01")).thenReturn(List.of(report, sensitive));
        when(translator.translate(Map.of("1", "Road closure"), "en", "zh")).thenReturn(Map.of("1", "道路封闭"));

        controller.overview("A01", "zh");
        assertEquals("道路封闭", report.get("displayTitle"));
        assertEquals(false, report.get("privacyProtected"));
        assertFalse(report.containsKey("title"));
        assertEquals("Contact person@example.test", sensitive.get("displayTitle"));
        assertEquals(true, sensitive.get("privacyProtected"));
        verify(translator).translate(Map.of("1", "Road closure"), "en", "zh");
        verifyNoMoreInteractions(translator);
    }

    @Test
    void privateCaseRequiresExplicitApprovalAndOwnership() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        ReflectionTestUtils.setField(controller, "translator", translator);
        when(mapper.translationSource(1)).thenReturn(Map.of("id", 1, "userId", 7, "title", "Road closure"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 7);
        assertEquals("400", assertThrows(CustomException.class, () -> controller.translateCase(
                Map.of("id", 1, "locale", "zh"), request)).getCode());
        request.setAttribute("authenticatedId", 8);
        assertEquals("403", assertThrows(CustomException.class, () -> controller.translateCase(
                Map.of("id", 1, "locale", "zh", "allowExternal", true), request)).getCode());
        verifyNoInteractions(translator);
        verify(mapper, never()).history(anyInt());
    }

    @Test
    void confirmedPrivateCaseTranslatesSafeFieldsAndNotesWithoutRawClientText() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        ReflectionTestUtils.setField(controller, "translator", translator);
        when(mapper.translationSource(1)).thenReturn(Map.of("id", 1, "userId", 7,
                "title", "Road closure", "description", "Contact person@example.test", "contentLang", "en"));
        when(mapper.history(1)).thenReturn(List.of(
                Map.of("id", 21, "operatorRole", "USER", "newStatus", "SUBMITTED", "note", "Private submission"),
                Map.of("id", 22, "operatorRole", "STAFF", "newStatus", "IN_PROGRESS", "note", "Work started"),
                Map.of("id", 23, "operatorRole", "STAFF", "newStatus", "IN_PROGRESS", "note", "Phone number 123456789")));
        Map<String, String> inputs = Map.of("f_title", "Road closure", "h_22", "Work started");
        when(translator.translatePrivate(inputs, "en", "zh"))
                .thenReturn(Map.of("f_title", "道路封闭", "h_22", "施工开始"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 7);
        Map<?, ?> result = (Map<?, ?>) controller.translateCase(Map.of("id", 1, "locale", "zh",
                "allowExternal", true, "withHistory", true, "title", "Injected client text"), request).getData();

        assertEquals(Map.of("title", "道路封闭"), result.get("fields"));
        assertEquals(Map.of("22", "施工开始"), result.get("history"));
        verify(translator).translatePrivate(inputs, "en", "zh");
        verifyNoMoreInteractions(translator);
    }
}
