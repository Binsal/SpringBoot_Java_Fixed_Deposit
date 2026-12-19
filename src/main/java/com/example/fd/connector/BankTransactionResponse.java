package com.example.fd.connector;

/** What the bank returns from both create and status: SUCCESS or FAILED (+ reason). */
public record BankTransactionResponse(
        String transactionRef,
        String status,
        String fdAccountNumber,
        String reason) {
}
