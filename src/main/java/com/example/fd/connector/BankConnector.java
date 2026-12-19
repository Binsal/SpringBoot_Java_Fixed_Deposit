package com.example.fd.connector;

import com.example.fd.exception.BankCreateTimeoutException;
import com.example.fd.exception.BankDuplicateTransactionException;
import com.example.fd.exception.BankTimeoutException;
import com.example.fd.exception.BankUnavailableException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * The only class that talks HTTP to the bank. It translates HTTP details into a small set of
 * exceptions; it does not decide business flow and it does not know about the circuit breaker.
 *
 * Retry rules live here, in one place:
 *   - status READ  : retried once on a connection failure (safe, read-only)
 *   - CREATE       : never retried, under any circumstances (moves money)
 */
@Component
public class BankConnector {

    private static final Logger log = LoggerFactory.getLogger(BankConnector.class);

    private final RestClient client;

    public BankConnector(RestClient client) {
        this.client = client;
    }

    // ------------------------------------------------------------------ status (read)

    /**
     * @return the bank's record, or empty if the bank has never heard of this reference (404)
     * @throws BankTimeoutException     the bank was too slow to answer
     * @throws BankUnavailableException 5xx, unusable answer, or bank unreachable (after one retry)
     */
    public Optional<BankTransactionResponse> findTransaction(String transactionRef) {
        try {
            return fetchStatus(transactionRef);
        } catch (ResourceAccessException first) {
            if (isReadTimeout(first)) {
                throw new BankTimeoutException("Bank status call timed out");
            }
            log.warn("Bank status call failed to connect, retrying once");
            try {
                return fetchStatus(transactionRef);
            } catch (ResourceAccessException second) {
                if (isReadTimeout(second)) {
                    throw new BankTimeoutException("Bank status call timed out");
                }
                throw new BankUnavailableException("Bank is not reachable");
            }
        }
    }

    private Optional<BankTransactionResponse> fetchStatus(String transactionRef) {
        return client.get()
                .uri("/transactions/{ref}", transactionRef)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 200) {
                        return Optional.ofNullable(response.bodyTo(BankTransactionResponse.class));
                    }
                    if (status == 404) {
                        return Optional.<BankTransactionResponse>empty();
                    }
                    throw new BankUnavailableException("Bank status call returned HTTP " + status);
                });
    }

    // ------------------------------------------------------------------ create (write)

    /**
     * Sends exactly ONE create request. There is no retry anywhere on this path.
     *
     * @throws BankDuplicateTransactionException bank answered 409 (reference already exists)
     * @throws BankCreateTimeoutException        outcome unknown: the bank may have created the FD
     * @throws BankUnavailableException          5xx / unusable answer / request never reached the bank
     */
    public BankTransactionResponse createFd(BankFdRequest request) {
        try {
            return client.post()
                    .uri("/fd")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((req, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 200) {
                            BankTransactionResponse body = response.bodyTo(BankTransactionResponse.class);
                            if (body == null) {
                                throw new BankUnavailableException("Bank create call returned an empty body");
                            }
                            return body;
                        }
                        if (status == 409) {
                            throw new BankDuplicateTransactionException(request.transactionRef());
                        }
                        throw new BankUnavailableException("Bank create call returned HTTP " + status);
                    });
        } catch (ResourceAccessException e) {
            if (requestNeverSent(e)) {
                throw new BankUnavailableException("Bank is not reachable");
            }
            // Timeout, or the connection broke after sending: we cannot know what the bank did.
            throw new BankCreateTimeoutException("Bank create call timed out; outcome unknown");
        }
    }

    // ------------------------------------------------------------------ helpers

    /** A read timeout (not a connect timeout): the bank accepted the call but did not answer in time. */
    private static boolean isReadTimeout(Throwable t) {
        if (hasCause(t, HttpConnectTimeoutException.class)) {
            return false;
        }
        return hasCause(t, HttpTimeoutException.class)
                || hasCause(t, SocketTimeoutException.class)
                || hasCause(t, TimeoutException.class);
    }

    /** The TCP connection was never established, so the bank cannot have seen the request. */
    private static boolean requestNeverSent(Throwable t) {
        return hasCause(t, ConnectException.class) || hasCause(t, HttpConnectTimeoutException.class);
    }

    private static boolean hasCause(Throwable t, Class<? extends Throwable> type) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (type.isInstance(c)) {
                return true;
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return false;
    }
}
