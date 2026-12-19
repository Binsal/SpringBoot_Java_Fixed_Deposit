package com.example.fd.dto;

import java.util.List;

/** One error shape for every error. */
public record ErrorResponse(
        String reasonCode,
        String message,
        RejectType rejectType,
        String transactionRef,
        List<FieldError> errors) {
}
