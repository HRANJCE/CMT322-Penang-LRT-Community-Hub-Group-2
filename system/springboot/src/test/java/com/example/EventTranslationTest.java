package com.example;

import com.example.controller.EventTranslationController;
import com.example.exception.CustomException;
import com.example.mapper.EventTranslationMapper;
import com.example.service.EventTranslationService;
import com.example.service.IndexTranslateService;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EventTranslationTest {
    EventTranslationMapper mapper;
    IndexTranslateService translator;
    EventTranslationService service;

    @BeforeEach void setup() {
        mapper=mock(EventTranslationMapper.class);
        translator=mock(IndexTranslateService.class);
        service=new EventTranslationService();
        ReflectionTestUtils.setField(service,"mapper",mapper);
        ReflectionTestUtils.setField(service,"translator",translator);
        when(mapper.claim(anyInt(),anyString(),anyString(),anyString(),anyString())).thenReturn(1);
    }

    private Map<String,Object> job(int id,String field,String raw,String hash,String locale) {
        return Map.of("eventId",id,"fieldName",field,"sourceText",raw,"sourceHash",hash,"targetLocale",locale);
    }
    private Map<String,Object> stored(int id,String field,String raw,String state,String text) {
        Map<String,Object> row=new HashMap<>();
        row.put("eventId",id); row.put("fieldName",field); row.put("sourceText",raw);
        row.put("status",state); row.put("translatedText",text); return row;
    }

    @Test void workerTranslatesIndependentPublishedFieldsAndPreservesDigits() {
        when(mapper.candidates()).thenReturn(List.of(
            job(5,"title","施工咨询会","h1","en"),job(5,"venue","珍珠路","h2","en"),
            job(5,"description","有10个座位","h3","en"),job(6,"title","123","h4","en"),
            job(5,"title","施工咨询会","h1","ms")));
        when(translator.translateEvent(anyMap(),eq("en"))).thenAnswer(inv -> {
            Map<String,String> inputs=inv.getArgument(0);
            assertEquals(3,inputs.size());
            assertTrue(inputs.containsValue("施工咨询会"));
            assertTrue(inputs.containsValue("珍珠路"));
            assertTrue(inputs.containsValue("有LRTMASKAEND个座位"));
            return Map.of("text1","Construction briefing","text2","Pearl Road","text3","There are LRTMASKAEND seats");
        });
        service.process();
        verify(mapper).finish(eq(5),eq("title"),eq("en"),eq("h1"),anyString(),eq("READY"),eq("Construction briefing"));
        verify(mapper).finish(eq(5),eq("venue"),eq("en"),eq("h2"),anyString(),eq("READY"),eq("Pearl Road"));
        verify(mapper).finish(eq(5),eq("description"),eq("en"),eq("h3"),anyString(),eq("READY"),eq("There are 10 seats"));
        verify(mapper).finish(eq(6),eq("title"),eq("en"),eq("h4"),anyString(),eq("SAME"),isNull());
        verify(translator,times(1)).translateEvent(anyMap(),anyString());
    }

    @Test void failedOrUnclaimedFieldsNeverOverwriteOriginals() {
        when(mapper.candidates()).thenReturn(List.of(job(5,"description","有10个座位","h1","ms"),
                job(6,"title","会议","h2","ms")));
        when(mapper.claim(eq(6),anyString(),anyString(),anyString(),anyString())).thenReturn(0);
        when(translator.translateEvent(anyMap(),eq("ms"))).thenReturn(Map.of("text1","Ada tempat duduk"));
        service.process();
        verify(mapper).finish(eq(5),eq("description"),eq("ms"),eq("h1"),anyString(),eq("RETRY"),isNull());
        verify(mapper,never()).finish(eq(6),anyString(),anyString(),anyString(),anyString(),anyString(),any());
    }

    @Test void snapshotReadsOnlyRequestedTargetAndFallsBackPerField() {
        when(mapper.results(List.of(5),"ms")).thenReturn(List.of(
                stored(5,"title","施工咨询会","READY","Sesi perundingan pembinaan"),
                stored(5,"venue","珍珠路",null,null),stored(5,"description","123",null,null)));
        Map<String,Map<String,Object>> snapshot=service.snapshot(List.of(5,5),"ms");
        Map<String,Object> fields=snapshot.get("5");
        assertEquals(Map.of("original","施工咨询会","state","READY","text","Sesi perundingan pembinaan"),fields.get("title"));
        assertEquals(Map.of("original","珍珠路","state","PENDING"),fields.get("venue"));
        assertEquals(Map.of("original","123","state","SAME"),fields.get("description"));
        verifyNoInteractions(translator);
        assertThrows(CustomException.class,()->service.snapshot(List.of(5),"fr"));
        assertThrows(CustomException.class,()->service.snapshot(List.of(-1),"en"));
        assertThrows(CustomException.class,()->service.snapshot(Collections.nCopies(21,5),"en"));
    }

    @Test void disabledWorkerLeavesTextAndDoesNotInvokeTranslator() {
        ReflectionTestUtils.setField(service,"enabled",false);
        service.process();
        verifyNoInteractions(mapper,translator);
        when(mapper.results(List.of(5),"en")).thenReturn(List.of(stored(5,"title","会议",null,null)));
        assertEquals(Map.of("original","会议","state","SKIPPED"),service.snapshot(List.of(5),"en").get("5").get("title"));
    }

    @Test void publicEndpointAndMapperUseBoundIdsAndPublishedSourceRevision() {
        Configuration config = new Configuration();
        config.addMapper(EventTranslationMapper.class);
        var sql = config.getMappedStatement(EventTranslationMapper.class.getName()+".results")
                .getBoundSql(Map.of("ids",List.of(5,6),"locale","zh"));
        assertEquals(3,sql.getParameterMappings().size());
        assertTrue(sql.getSql().contains("e.status='PUBLISHED'"));
        assertTrue(sql.getSql().contains("t.source_hash=s.source_hash"));
        assertFalse(sql.getSql().contains("pass_token"));
        var candidateSql=config.getMappedStatement(EventTranslationMapper.class.getName()+".candidates")
                .getBoundSql(Map.of()).getSql();
        assertTrue(candidateSql.contains("e.status='PUBLISHED'"));
        assertTrue(candidateSql.contains("t.attempt_count<3"));
        EventTranslationController controller=new EventTranslationController();
        ReflectionTestUtils.setField(controller,"translations",service);
        MockHttpServletResponse response=new MockHttpServletResponse();
        when(mapper.results(List.of(5),"zh")).thenReturn(List.of());
        assertEquals("200",controller.translations(List.of(5),"zh",response).getCode());
        assertEquals("no-store",response.getHeader("Cache-Control"));
    }
}
