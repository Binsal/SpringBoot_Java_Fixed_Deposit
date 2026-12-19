package com.example.fd.exception;

import com.example.fd.dto.ErrorResponse;
import com.example.fd.dto.RejectType;
import com.example.fd.web.RequestLog;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns every failure into the single public error shape. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex, HttpServletRequest request) {
        RequestLog.record(request, ex.getTransactionRef(), ex.getReasonCode());
        return ResponseEntity.status(ex.getStatus()).body(new ErrorResponse(
                ex.getReasonCode(), ex.getMessage(), ex.getRejectType(), ex.getTransactionRef(), ex.getErrors()));
    }

    /** Malformed / missing JSON body. The exception message can echo request content, so it is never logged. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpServletRequest request) {
        RequestLog.record(request, null, "INVALID_REQUEST_BODY");
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "INVALID_REQUEST_BODY", "Request body is missing or malformed", RejectType.HARD, null, List.of()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleAny(Exception ex, HttpServletRequest request) {
        // Spring MVC's own exceptions (405, 404 for unknown URL, 415 ...) carry their status.
        if (ex instanceof org.springframework.web.ErrorResponse mvcError) {
            HttpStatusCode status = mvcError.getStatusCode();
            RequestLog.record(request, null, "REQUEST_REJECTED");
            return ResponseEntity.status(status).body(new ErrorResponse(
                    "REQUEST_REJECTED", "Request cannot be processed", RejectType.HARD, null, List.of()));
        }
        // Only the type and location are logged: never the message, which could contain request data.
        StackTraceElement where = ex.getStackTrace().length > 0 ? ex.getStackTrace()[0] : null;
        log.error("Unexpected error type={} at={}", ex.getClass().getName(), where);
        RequestLog.record(request, null, "INTERNAL_ERROR");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(
                "INTERNAL_ERROR", "Unexpected error", RejectType.SOFT, null, List.of()));
    }
}
