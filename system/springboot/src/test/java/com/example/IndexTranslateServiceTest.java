package com.example;

import com.example.mapper.IndexTranslationCacheMapper;
import com.example.service.IndexTranslateService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Local HTTP mock: verifies real request/response parsing without calling the public API.
 */
class IndexTranslateServiceTest {
    private HttpServer server;
    private final ObjectMapper json = new ObjectMapper();

    @AfterEach
    void cleanup() {
        if (server != null) {
            server.stop(0);
        }
    }

    private IndexTranslateService create(IndexTranslationCacheMapper mapper, String url) {
        IndexTranslateService service = new IndexTranslateService();
        ReflectionTestUtils.setField(service, "cache", mapper);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "apiUrl", url);
        return service;
    }

    @Test
    void freePublicApiShapeAndMalayTranslationAreParsedAndCached() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", (exchange) -> {
            requests.incrementAndGet();
            assertEquals("POST", exchange.getRequestMethod());
            assertEquals("Index-Translate-Client/1.0", exchange.getRequestHeaders().getFirst("User-Agent"));
            JsonNode body = json.readTree(exchange.getRequestBody());
            assertEquals("Index-Translate-35B-A3B", body.path("model").asText());
            assertFalse(body.path("chat_template_kwargs").path("enable_thinking").asBoolean());
            assertTrue(body.path("messages").path(0).path("content").asText().contains("Bahasa Melayu"));
            byte[] response = "{\"choices\":[{\"message\":{\"content\":\"{\\\"1_title\\\":\\\"Jalan ditutup\\\"}\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        var service = create(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
        var translated = service.translate(Map.of("1_title", "Road closed"), "ms");
        assertEquals("Jalan ditutup", translated.get("1_title"));
        assertEquals(1, requests.get());
        verify(mapper).save(matches("[a-f0-9]{64}"), eq("en"), eq("ms"), eq("Jalan ditutup"));
    }

    @Test
    void usesExistingCacheWithoutAnyNetworkRequest() {
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        when(mapper.find(anyString(), eq("en"), eq("zh"))).thenReturn("道路封闭");
        var service = create(mapper, "http://127.0.0.1:1/not-running");
        assertEquals("道路封闭", service.translate(Map.of("1_title", "Road closed"), "zh").get("1_title"));
        verify(mapper, never()).save(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void repeatedPublicTextUsesOneCacheLookup() {
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        when(mapper.find(anyString(), eq("en"), eq("zh"))).thenReturn("道路封闭");
        var service = create(mapper, "http://127.0.0.1:1/not-running");

        var result = service.translateOfficial(Map.of("1_title", "Road closed", "2_title", "Road closed"), "zh");
        assertEquals(Map.of("1_title", "道路封闭", "2_title", "道路封闭"), result);
        verify(mapper, times(1)).find(anyString(), eq("en"), eq("zh"));
        verify(mapper, never()).save(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void numericOfficialFieldsSkipCacheAndNetwork() {
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        var service = create(mapper, "http://127.0.0.1:1/not-running");
        var numbers = Map.of("1_title", "888888888888888", "1_content", "34567",
                "2_title", "000123", "2_content", "１２３４５");
        assertTrue(service.translateOfficial(numbers, "zh").isEmpty());
        assertTrue(service.translateOfficial(numbers, "ms").isEmpty());
        verifyNoInteractions(mapper);
    }

    @Test
    void mixedOfficialFieldsStillTranslateText() {
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        when(mapper.find(anyString(), eq("en"), eq("ms"))).thenReturn("Berita baik!");
        var service = create(mapper, "http://127.0.0.1:1/not-running");
        var result = service.translateOfficial(Map.of("1_title", "Good news!",
                "1_content", "76545678", "2_title", "34567"), "ms");
        assertEquals(Map.of("1_title", "Berita baik!"), result);
        verify(mapper, times(1)).find(anyString(), eq("en"), eq("ms"));
        verify(mapper, never()).save(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void upstreamFailureLeavesEmptyTranslationRatherThanLeakingEnglish() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", (exchange) -> {
            byte[] response = "rate limited".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        var service = create(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
        assertTrue(service.translate(Map.of("1_title", "Road closed"), "ms").isEmpty());
        verify(mapper, never()).save(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void chineseToEnglishUsesCorrectLanguageAndCacheKey() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", (exchange) -> {
            JsonNode body = json.readTree(exchange.getRequestBody());
            String prompt = body.path("messages").path(0).path("content").asText();
            assertTrue(prompt.contains("from Simplified Chinese into English (en)"));
            byte[] response = "{\"choices\":[{\"message\":{\"content\":\"{\\\"1_title\\\":\\\"Road works\\\"}\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        var service = create(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
        var translated = service.translate(Map.of("1_title", "道路施工"), "zh", "en");
        assertEquals("Road works", translated.get("1_title"));
        verify(mapper).save(matches("[a-f0-9]{64}"), eq("zh"), eq("en"), eq("Road works"));
    }
    @Test
    void privateTranslationUsesOpaqueKeysAndNeverPersistsOrSendsSensitiveFields() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        String[] prompt = new String[1];
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.incrementAndGet();
            JsonNode body = json.readTree(exchange.getRequestBody());
            prompt[0] = body.path("messages").path(0).path("content").asText();
            String content = json.writeValueAsString(Map.of("text1", "道路封闭"));
            byte[] response = json.writeValueAsBytes(Map.of("choices", java.util.List.of(
                    Map.of("message", Map.of("content", content)))));
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        IndexTranslationCacheMapper mapper = mock(IndexTranslationCacheMapper.class);
        var service = create(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");
        var translated = service.translatePrivate(Map.of("case_482_title", "Road closure",
                "case_482_description", "Contact person@example.test"), "en", "zh");
        assertEquals(Map.of("case_482_title", "道路封闭"), translated);
        assertEquals(1, requests.get());
        assertTrue(prompt[0].contains("Road closure"));
        assertFalse(prompt[0].contains("case_482"));
        assertFalse(prompt[0].contains("person@example.test"));
        verifyNoInteractions(mapper);
    }
}
