package com.example.fd.exception;

import com.example.fd.dto.FieldError;
import com.example.fd.dto.RejectType;
import java.util.List;
import org.springframework.http.HttpStatus;

/** An error that is mapped 1:1 onto the public error response. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String reasonCode;
    private final RejectType rejectType;
    private final String transactionRef;
    private final List<FieldError> errors;

    public ApiException(HttpStatus status, String reasonCode, String message, RejectType rejectType,
                        String transactionRef, List<FieldError> errors) {
        super(message);
        this.status = status;
        this.reasonCode = reasonCode;
        this.rejectType = rejectType;
        this.transactionRef = transactionRef;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public static ApiException validation(String transactionRef, List<FieldError> errors) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed",
                RejectType.HARD, transactionRef, errors);
    }

    public static ApiException bankUnavailable(String transactionRef) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BANK_UNAVAILABLE",
                "Bank system is unavailable", RejectType.SOFT, transactionRef, List.of());
    }

    public static ApiException notFound(String transactionRef) {
        return new ApiException(HttpStatus.NOT_FOUND, "DEPOSIT_NOT_FOUND",
                "No deposit found for this transaction reference", RejectType.HARD, transactionRef, List.of());
    }

    public HttpStatus getStatus() { return status; }
    public String getReasonCode() { return reasonCode; }
    public RejectType getRejectType() { return rejectType; }
    public String getTransactionRef() { return transactionRef; }
    public List<FieldError> getErrors() { return errors; }
}
