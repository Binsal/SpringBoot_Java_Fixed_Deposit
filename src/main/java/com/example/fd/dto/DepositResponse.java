package com.example.fd.dto;

/** One response shape for every non-error outcome. */
public record DepositResponse(
        String transactionRef,
        DepositStatus status,
        String fdAccountNumber,
        String reasonCode,
        String maskedSourceAccount) {

    public static DepositResponse pending(String transactionRef, String maskedSourceAccount) {
        return new DepositResponse(transactionRef, DepositStatus.PENDING, null, null, maskedSourceAccount);
    }
}
