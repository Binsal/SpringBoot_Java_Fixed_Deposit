package com.example.fd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.fd.connector.BankConnector;
import com.example.fd.connector.BankFdRequest;
import com.example.fd.exception.BankCreateTimeoutException;
import com.example.fd.exception.BankTimeoutException;
import com.example.fd.exception.BankUnavailableException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Bonus: the status read is retried once on a connection failure; the create call is never retried. */
class BankConnectorRetryTest {

    private final AtomicInteger attempts = new AtomicInteger();

    private BankConnector connectorFailingWith(IOException failure) {
        ClientHttpRequestFactory factory = (uri, method) -> {
            attempts.incrementAndGet();
            throw failure;
        };
        RestClient client = RestClient.builder()
                .baseUrl("http://bank.invalid")
                .requestFactory(factory)
                .build();
        return new BankConnector(client);
    }

    private static BankFdRequest sampleRequest() {
        return new BankFdRequest("FD1a2b3c4d5e6f7a8b9c", "CUST-1001", "501234567890", 25000, 12);
    }

    @Test
    void statusRead_isRetriedOnceOnConnectionFailure() {
        BankConnector connector = connectorFailingWith(new ConnectException("connection refused"));

        assertThatThrownBy(() -> connector.findTransaction("FD1a2b3c4d5e6f7a8b9c"))
                .isInstanceOf(BankUnavailableException.class);

        assertThat(attempts.get()).isEqualTo(2);     // original + exactly one retry
    }

    @Test
    void statusRead_isNotRetriedOnTimeout() {
        BankConnector connector = connectorFailingWith(new SocketTimeoutException("Read timed out"));

        assertThatThrownBy(() -> connector.findTransaction("FD1a2b3c4d5e6f7a8b9c"))
                .isInstanceOf(BankTimeoutException.class);

        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void create_isNeverRetried_onConnectionFailure() {
        BankConnector connector = connectorFailingWith(new ConnectException("connection refused"));

        assertThatThrownBy(() -> connector.createFd(sampleRequest()))
                .isInstanceOf(BankUnavailableException.class);

        assertThat(attempts.get()).isEqualTo(1);
    }

    @Test
    void create_isNeverRetried_onTimeout_andOutcomeIsReportedAsUnknown() {
        BankConnector connector = connectorFailingWith(new SocketTimeoutException("Read timed out"));

        assertThatThrownBy(() -> connector.createFd(sampleRequest()))
                .isInstanceOf(BankCreateTimeoutException.class);

        assertThat(attempts.get()).isEqualTo(1);
    }
}
