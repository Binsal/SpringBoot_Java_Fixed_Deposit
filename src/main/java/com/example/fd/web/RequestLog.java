package com.example.fd.web;

import jakarta.servlet.http.HttpServletRequest;

/** Lets controller / exception handler hand the transactionRef and outcome to the logging filter. */
public final class RequestLog {

    static final String REF_ATTR = RequestLog.class.getName() + ".ref";
    static final String OUTCOME_ATTR = RequestLog.class.getName() + ".outcome";

    private RequestLog() {
    }

    public static void record(HttpServletRequest request, String transactionRef, String outcome) {
        if (transactionRef != null) {
            request.setAttribute(REF_ATTR, transactionRef);
        }
        request.setAttribute(OUTCOME_ATTR, outcome);
    }
}
