package com.finbooks.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    /** Runs the filter; returns the id that log lines saw while the request was handled. */
    private String run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, response, (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY)));
        return seen.get();
    }

    @Test
    void aNewIdIsInTheLogsAndTheResponse_andClearedAfterwards() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        String id = run(new MockHttpServletRequest("GET", "/api/health"), response);

        assertThat(id).matches("[0-9a-f-]{36}");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(id);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();   // the next request on this thread starts clean
    }

    @Test
    void aSafeIdFromTheProxyIsKept_anUnsafeOneReplaced() throws Exception {
        MockHttpServletRequest fromProxy = new MockHttpServletRequest("GET", "/");
        fromProxy.addHeader(RequestIdFilter.HEADER, "render-abc-12345");
        assertThat(run(fromProxy, new MockHttpServletResponse())).isEqualTo("render-abc-12345");

        MockHttpServletRequest forged = new MockHttpServletRequest("GET", "/");
        forged.addHeader(RequestIdFilter.HEADER, "x\n{\"level\":\"ERROR\"}");   // log injection attempt
        assertThat(run(forged, new MockHttpServletResponse())).matches("[0-9a-f-]{36}");
    }
}
