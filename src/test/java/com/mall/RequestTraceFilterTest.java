package com.mall;

import com.mall.config.RequestTraceFilter;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;

class RequestTraceFilterTest {
    @Test void traceEndsEvenWhenWritingHeadersFails() {
        var response = new MockHttpServletResponse() {
            @Override public void setHeader(String name, String value) {
                throw new IllegalStateException();
            }
        };
        assertThrows(IllegalStateException.class, () ->
            new RequestTraceFilter().doFilter(new MockHttpServletRequest(), response, (req,res) -> fail()));
        assertNull(MDC.get("traceId"));
    }

    @Test void traceMatchesResponseAndEndsOnFailure() {
        var response = new MockHttpServletResponse();
        assertThrows(IOException.class, () ->
            new RequestTraceFilter().doFilter(new MockHttpServletRequest(), response, (req,res) -> {
                String id = response.getHeader("X-Trace-Id");
                assertEquals(UUID.fromString(id).toString(), MDC.get("traceId"));
                assertEquals("no-store", response.getHeader("Cache-Control"));
                throw new IOException();
            }));
        assertNull(MDC.get("traceId"));
    }
}
