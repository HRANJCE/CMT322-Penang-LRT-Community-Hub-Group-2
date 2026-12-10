package com.example.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.CorsFilter;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class CorsConfigTest {

    private CorsFilter createFilter() {
        return new CorsConfig("http://localhost:5173,http://127.0.0.1:5173").corsFilter();
    }

    @Test
    void allowsConfiguredOriginAndRequiredHeaders() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/login");
        request.addHeader("Origin", "http://localhost:5173");
        request.addHeader("Access-Control-Request-Method", "POST");
        request.addHeader("Access-Control-Request-Headers", "content-type,token,x-language");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        createFilter().doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertEquals(200, response.getStatus());
        assertEquals("http://localhost:5173", response.getHeader("Access-Control-Allow-Origin"));
        assertTrue(response.getHeader("Access-Control-Allow-Headers").toLowerCase().contains("token"));
        assertFalse(chainCalled.get());
    }

    @Test
    void rejectsUnconfiguredOrigin() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login");
        request.addHeader("Origin", "https://untrusted.example");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        createFilter().doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertEquals(403, response.getStatus());
        assertFalse(chainCalled.get());
        assertNull(response.getHeader("Access-Control-Allow-Origin"));
    }

    @Test
    void allowsConfiguredOriginForActualRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/notice/selectAll");
        request.addHeader("Origin", "http://127.0.0.1:5173");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        createFilter().doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertEquals(200, response.getStatus());
        assertEquals("http://127.0.0.1:5173", response.getHeader("Access-Control-Allow-Origin"));
        assertTrue(chainCalled.get());
    }

    @Test
    void rejectsWildcardConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new CorsConfig("*"));
    }
}
