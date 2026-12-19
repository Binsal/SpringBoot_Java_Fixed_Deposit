package com.example.fd.exception;

/**
 * The CREATE call timed out (or the connection broke after the request was sent).
 * The bank may or may not have opened the FD, so the caller must be told PENDING
 * and find out later through the status API. Never retried automatically.
 */
public class BankCreateTimeoutException extends BankTimeoutException {
    public BankCreateTimeoutException(String message) {
        super(message);
    }
}
