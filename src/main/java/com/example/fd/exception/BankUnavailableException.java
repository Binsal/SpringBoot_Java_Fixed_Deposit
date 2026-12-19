package com.example.fd.exception;

/**
 * The bank answered 5xx / something unusable, or could not be reached at all,
 * or the circuit breaker is open. Nothing was (knowingly) created. Counts as a breaker failure.
 */
public class BankUnavailableException extends RuntimeException {
    public BankUnavailableException(String message) {
        super(message);
    }
}
