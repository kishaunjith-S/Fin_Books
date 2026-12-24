package com.finbooks.common.web;

import java.io.IOException;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * TEMPORARY, off unless finbooks.debug.client-address=true. Shows a caller which address the
 * app sees for it and the proxy headers that arrived, in the X-Debug-Client response header,
 * so the rate limiter's view can be checked behind a host's proxy (Phase 10c, Render behind
 * Cloudflare). Each caller sees only its own request. To be removed once the fix is chosen.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@ConditionalOnProperty(name = "finbooks.debug.client-address", havingValue = "true")
public class ClientAddressProbe extends OncePerRequestFilter {

    static final String HEADER = "X-Debug-Client";
    private static final String[] PROXY_HEADERS = {
            "X-Forwarded-For", "CF-Connecting-IP", "True-Client-IP", "X-Real-IP", "X-Forwarded-Proto"};

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        StringBuilder seen = new StringBuilder("remote=").append(request.getRemoteAddr());
        for (String name : PROXY_HEADERS) {
            seen.append("; ").append(name).append('=').append(printable(request.getHeader(name)));
        }
        response.setHeader(HEADER, seen.toString());
        chain.doFilter(request, response);
    }

    private static String printable(String value) {
        if (value == null) {
            return "-";
        }
        String clean = value.replaceAll("[^\\x20-\\x7E]", "?");
        return clean.length() > 200 ? clean.substring(0, 200) : clean;
    }
}
