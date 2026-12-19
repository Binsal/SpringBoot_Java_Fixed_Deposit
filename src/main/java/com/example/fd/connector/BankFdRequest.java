package com.example.fd.connector;

/** Body of the bank's create-FD API. */
public record BankFdRequest(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        long amount,
        int tenureMonths) {

    /** Never print the raw account. */
    @Override
    public String toString() {
        return "BankFdRequest[transactionRef=" + transactionRef + "]";
    }
}
