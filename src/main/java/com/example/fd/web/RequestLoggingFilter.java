package com.example.fd.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * One log line per /v1 request: transactionRef, outcome, time taken.
 * No headers, no bodies, no account numbers.
 */
@Component
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("fd.request");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long millis = (System.nanoTime() - start) / 1_000_000;
            Object ref = request.getAttribute(RequestLog.REF_ATTR);
            Object outcome = request.getAttribute(RequestLog.OUTCOME_ATTR);
            log.info("transactionRef={} outcome={} httpStatus={} durationMs={}",
                    sanitize(ref), sanitize(outcome), response.getStatus(), millis);
        }
    }

    /** Keeps caller-controlled text (e.g. a path variable) from forging log lines. */
    private static String sanitize(Object value) {
        if (value == null) {
            return "-";
        }
        String s = value.toString().replaceAll("[^A-Za-z0-9_\\-]", "_");
        return s.length() > 40 ? s.substring(0, 40) : s;
    }
}
