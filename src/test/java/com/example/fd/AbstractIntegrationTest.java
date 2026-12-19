package com.example.fd;

import com.example.fd.connector.BankCircuitBreaker;
import com.example.fd.fakebank.FakeBankService;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Starts the real application on a real port. The service reaches the fake bank over real HTTP,
 * exactly as it would reach an external bank.
 *
 * Timings are shortened for tests: bank read timeout 1s, "slow" bank answers after 3s.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"bank.read-timeout=1s", "fake-bank.slow-delay=3s"})
abstract class AbstractIntegrationTest {

    static final String ACCOUNT = "501234567890";
    static final String CLIENT = "novio";

    private static final int PORT = freePort();

    @DynamicPropertySource
    static void ports(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("bank.base-url", () -> "http://localhost:" + PORT + "/fake-bank");
    }

    @Autowired
    protected TestRestTemplate rest;
    @Autowired
    protected FakeBankService fakeBank;
    @Autowired
    protected BankCircuitBreaker breaker;

    @BeforeEach
    void resetSharedState() {
        fakeBank.reset();
        breaker.reset();
    }

    protected static Map<String, Object> body(long amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("customerRef", "CUST-1001");
        body.put("sourceAccount", ACCOUNT);
        body.put("amount", amount);
        body.put("tenureMonths", 12);
        return body;
    }

    protected ResponseEntity<JsonNode> post(String key, long amount) {
        return post(key, CLIENT, body(amount));
    }

    protected ResponseEntity<JsonNode> post(String key, String clientId, Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (key != null) {
            headers.set("Idempotency-Key", key);
        }
        if (clientId != null) {
            headers.set("X-Client-Id", clientId);
        }
        return rest.exchange("/v1/deposits", HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> get(String transactionRef) {
        return rest.exchange("/v1/deposits/" + transactionRef, HttpMethod.GET, null, JsonNode.class);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
