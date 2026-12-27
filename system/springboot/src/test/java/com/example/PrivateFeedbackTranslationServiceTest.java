package com.example;

import com.example.mapper.FeedbackMapper;
import com.example.mapper.FeedbackTranslationMapper;
import com.example.service.FeedbackTranslationText;
import com.example.service.IndexTranslateService;
import com.example.service.PrivateFeedbackTranslationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PrivateFeedbackTranslationServiceTest {
    @Test
    void masksNumbersAndContactsAndDoesNotSendCredentials() {
        String raw="Road 123456789 damaged. Contact foo@example.test";
        var screened=FeedbackTranslationText.prepare(raw);
        assertNotNull(screened);
        assertFalse(screened.screened().contains("123456789"));
        assertFalse(screened.screened().contains("foo@example.test"));
        assertEquals(raw,screened.restore(screened.screened()));
        assertNull(screened.restore("Missing protected placeholders"));
        assertNull(FeedbackTranslationText.prepare("password secret123"));
        assertTrue(FeedbackTranslationText.neutral("5.34119, 100.30174"));
        assertEquals("en",FeedbackTranslationText.source("road damage","zh"));
        assertEquals("ms",FeedbackTranslationText.source("jalan rosak","en"));
    }

    @Test
    void independentlyGeneratesAndStoresTranslationsAndSkipsNumericInput() {
        FeedbackTranslationMapper jobs=mock(FeedbackTranslationMapper.class);
        FeedbackMapper feedback=mock(FeedbackMapper.class);
        IndexTranslateService translator=mock(IndexTranslateService.class);
        PrivateFeedbackTranslationService service=service(jobs,feedback,translator);
        String hash=FeedbackTranslationText.hash("Road closure","en");
        String numeric=FeedbackTranslationText.hash("5.34, 100.30","en");
        when(jobs.feedbackCandidates()).thenReturn(List.of(
                job("title","Road closure",hash,"zh"),
                job("location","5.34, 100.30",numeric,"zh")));
        when(jobs.historyCandidates()).thenReturn(List.of());
        when(jobs.claimFeedback(eq(1),anyString(),eq("zh"),anyString(),anyString())).thenReturn(1);
        when(translator.translatePrivate(Map.of("text1","Road closure"),"auto","zh"))
                .thenReturn(Map.of("text1","道路封闭"));
        service.process();
        verify(jobs).finishFeedback(eq(1),eq("title"),eq("zh"),eq(hash),anyString(),eq("READY"),eq("道路封闭"));
        verify(jobs).finishFeedback(eq(1),eq("location"),eq("zh"),eq(numeric),anyString(),eq("SAME"),isNull());
        verify(translator,times(1)).translatePrivate(anyMap(),eq("auto"),eq("zh"));
    }

    @Test
    void snapshotOnlyUsesMatchingRevisionAndDoesNotTranslateOnRead() {
        FeedbackTranslationMapper jobs=mock(FeedbackTranslationMapper.class);
        FeedbackMapper feedback=mock(FeedbackMapper.class);
        IndexTranslateService translator=mock(IndexTranslateService.class);
        PrivateFeedbackTranslationService service=service(jobs,feedback,translator);
        Map<String,Object> record=Map.of("title","Road closure","contentLang","en","staffReply","New reply","replyLang","en");
        when(jobs.feedbackResults(1,"zh")).thenReturn(List.of(
            Map.of("fieldName","title","sourceHash",FeedbackTranslationText.hash("Road closure","en"),"status","READY","translatedText","道路封闭"),
            Map.of("fieldName","staffReply","sourceHash",FeedbackTranslationText.hash("Old reply","en"),"status","READY","translatedText","旧回复")));
        when(jobs.historyResults(1,"zh")).thenReturn(List.of());
        when(feedback.history(1)).thenReturn(List.of(
            Map.of("id",2,"operatorRole","USER","oldStatus","SUBMITTED","newStatus","SUBMITTED","actionType","REPLY","note","Please repair","noteLang","en")));
        var result=service.snapshot(1,record,"zh",true);
        assertEquals(Map.of("title","道路封闭"),result.get("fields"));
        assertEquals("PENDING",((Map<?,?>)result.get("fieldStates")).get("staffReply"));
        assertEquals("PENDING",((Map<?,?>)result.get("historyStates")).get("2"));
        verifyNoInteractions(translator);
    }

    @Test
    void unavailableResultIsRetriedWithoutOverwritingOriginal() {
        FeedbackTranslationMapper jobs=mock(FeedbackTranslationMapper.class);
        IndexTranslateService translator=mock(IndexTranslateService.class);
        PrivateFeedbackTranslationService service=service(jobs,mock(FeedbackMapper.class),translator);
        String hash=FeedbackTranslationText.hash("Road closure","en");
        when(jobs.feedbackCandidates()).thenReturn(List.of(job("title","Road closure",hash,"ms")));
        when(jobs.historyCandidates()).thenReturn(List.of());
        when(jobs.claimFeedback(eq(1),eq("title"),eq("ms"),eq(hash),anyString())).thenReturn(1);
        when(translator.translatePrivate(anyMap(),eq("auto"),eq("ms"))).thenReturn(Map.of());
        service.process();
        verify(jobs).finishFeedback(eq(1),eq("title"),eq("ms"),eq(hash),anyString(),eq("RETRY"),isNull());
    }

    private static Map<String,Object> job(String field,String raw,String hash,String target) {
        return Map.of("rowId",1,"caseId",1,"fieldName",field,"sourceText",raw,"sourceHint","en","sourceHash",hash,"targetLocale",target);
    }
    private static PrivateFeedbackTranslationService service(FeedbackTranslationMapper jobs,FeedbackMapper feedback,IndexTranslateService translator) {
        PrivateFeedbackTranslationService service=new PrivateFeedbackTranslationService();
        ReflectionTestUtils.setField(service,"jobs",jobs);
        ReflectionTestUtils.setField(service,"feedback",feedback);
        ReflectionTestUtils.setField(service,"translator",translator);
        return service;
    }
}
