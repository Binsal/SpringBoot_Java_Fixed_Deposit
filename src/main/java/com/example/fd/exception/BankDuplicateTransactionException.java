package com.example.fd.exception;

/** The bank said 409 DUPLICATE_TRANSACTION: that reference already exists at the bank. */
public class BankDuplicateTransactionException extends RuntimeException {
    public BankDuplicateTransactionException(String transactionRef) {
        super("Bank already knows transaction " + transactionRef);
    }
}
