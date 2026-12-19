package com.example.fd.fakebank;

public record FakeBankCreateRequest(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        long amount,
        int tenureMonths) {
}
