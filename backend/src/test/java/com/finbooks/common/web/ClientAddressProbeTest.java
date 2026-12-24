package com.finbooks.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ClientAddressProbeTest {

    @Test
    void showsTheAddressAndProxyHeadersTheAppSaw() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "203.0.113.5, 162.158.1.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ClientAddressProbe().doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(ClientAddressProbe.HEADER))
                .startsWith("remote=10.0.0.5; X-Forwarded-For=203.0.113.5, 162.158.1.1; CF-Connecting-IP=-");
    }
}
