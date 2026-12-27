package com.example;

import com.example.controller.IndexFeedbackTranslationController;
import com.example.controller.StationController;
import com.example.exception.CustomException;
import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackMapMapper;
import com.example.mapper.StationFeedbackMapper;
import com.example.service.IndexTranslateService;
import com.example.service.PrivateFeedbackTranslationService;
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
    void ownerReadsSavedTranslationWithoutExternalCall() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        PrivateFeedbackTranslationService saved = mock(PrivateFeedbackTranslationService.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        ReflectionTestUtils.setField(controller, "privateTranslations", saved);
        Map<String,Object> source = Map.of("userId", 7, "description", "Private text");
        Map<String,Object> result = Map.of("fields", Map.of("description", "私人文本"), "history", Map.of());
        when(mapper.translationSource(1)).thenReturn(source);
        when(saved.snapshot(1, source, "zh", true)).thenReturn(result);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 7);
        assertEquals(Map.of("1", result), controller.cases("1", "zh", true, request).getData());
        verifyNoInteractions(translator);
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
        when(mapper.publicPinById(1)).thenReturn(Map.of("title", "Road closure", "location", "Call +60 12-345 6789"));
        when(mapper.publicPinById(2)).thenReturn(null);
        PrivateFeedbackTranslationService saved=mock(PrivateFeedbackTranslationService.class);
        ReflectionTestUtils.setField(controller,"privateTranslations",saved);
        when(saved.publicFields(eq(1),anyMap(),eq("zh"),eq(List.of("title","location"))))
                .thenReturn(Map.of("title","道路封闭"));
        assertEquals(Map.of("1", Map.of("title", "道路封闭")), controller.pins("1,2", "zh").getData());
        verifyNoInteractions(translator);
        verifyNoMoreInteractions(translator);
    }

    @Test
    void approvedStationTitleIsTranslatedButSensitiveTitleStaysOriginal() {
        StationController controller = new StationController();
        StationFeedbackMapper mapper = mock(StationFeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        ReflectionTestUtils.setField(controller, "stationFeedback", mapper);
        Map<String, Object> report = new LinkedHashMap<>(Map.of("id", 1, "title", "Road closure", "contentLang", "en"));
        Map<String, Object> sensitive = new LinkedHashMap<>(Map.of("id", 2, "title", "Contact person@example.test", "contentLang", "en"));
        when(mapper.publicCases("A01")).thenReturn(List.of(report, sensitive));
        PrivateFeedbackTranslationService saved=mock(PrivateFeedbackTranslationService.class);
        ReflectionTestUtils.setField(controller,"privateTranslations",saved);
        when(saved.publicFields(eq(1),anyMap(),eq("zh"),eq(List.of("title")))).thenReturn(Map.of("title","道路封闭"));
        when(saved.publicFields(eq(2),anyMap(),eq("zh"),eq(List.of("title")))).thenReturn(Map.of());
        controller.overview("A01", "zh");
        assertEquals("道路封闭", report.get("displayTitle"));
        assertEquals(false, report.get("privacyProtected"));
        assertFalse(report.containsKey("title"));
        assertEquals("Contact person@example.test", sensitive.get("displayTitle"));
        assertEquals(true, sensitive.get("privacyProtected"));
        verifyNoInteractions(translator);
        verifyNoMoreInteractions(translator);
    }

    @Test
    void oldPostIsReadOnlyWithoutPermissionPopupAndStillRequiresOwnership() {
        IndexFeedbackTranslationController controller = new IndexFeedbackTranslationController();
        FeedbackMapper mapper = mock(FeedbackMapper.class);
        IndexTranslateService translator = mock(IndexTranslateService.class);
        PrivateFeedbackTranslationService saved = mock(PrivateFeedbackTranslationService.class);
        ReflectionTestUtils.setField(controller, "feedback", mapper);
        ReflectionTestUtils.setField(controller, "privateTranslations", saved);
        Map<String,Object> original = Map.of("id", 1, "userId", 7, "title", "Road closure");
        Map<String,Object> result = Map.of("fields", Map.of("title", "道路封闭"), "history", Map.of());
        when(mapper.translationSource(1)).thenReturn(original);
        when(saved.snapshot(1, original, "zh", true)).thenReturn(result);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("authenticatedRole", "USER");
        request.setAttribute("authenticatedId", 7);
        assertEquals(result, controller.translateCase(Map.of("id", 1, "locale", "zh",
                "withHistory", true, "title", "Injected client text"), request).getData());
        request.setAttribute("authenticatedId", 8);
        assertEquals("403", assertThrows(CustomException.class, () -> controller.translateCase(
                Map.of("id", 1, "locale", "zh", "withHistory", true), request)).getCode());
        verify(saved, times(1)).snapshot(1,original,"zh",true);
        verifyNoInteractions(translator);
        verify(mapper, never()).history(anyInt());
    }
}
