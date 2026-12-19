package com.example.fd.fakebank;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FakeBankTransaction(
        String transactionRef,
        String status,
        String fdAccountNumber,
        String reason) {
}
