package com.example.fd.exception;

/** A bank call timed out. Counts as a breaker failure. */
public class BankTimeoutException extends RuntimeException {
    public BankTimeoutException(String message) {
        super(message);
    }
}
