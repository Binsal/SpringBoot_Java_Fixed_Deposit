package com.example.fd.connector;

import com.example.fd.config.BankProperties;
import com.example.fd.exception.BankTimeoutException;
import com.example.fd.exception.BankUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Circuit breaker around bank interactions.
 *
 * One "call" through this breaker = one complete bank interaction of a request
 * (status check, then create if needed). That matters: if every individual HTTP call were counted,
 * the successful "not found" status check before each create would keep resetting the failure
 * streak and the breaker would never open while the bank is down.
 *
 * Window of N calls, opens at 100% failure => N failures in a row.
 * Failures = 503 / timeout / unreachable. Business answers (FAILED, 404, 409) count as healthy.
 */
@Component
public class BankCircuitBreaker {

    private final CircuitBreaker breaker;

    public BankCircuitBreaker(BankProperties props) {
        int n = props.circuitBreaker().failureThreshold();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(n)
                .minimumNumberOfCalls(n)
                .failureRateThreshold(100f)
                .waitDurationInOpenState(props.circuitBreaker().openDuration())
                .permittedNumberOfCallsInHalfOpenState(1)
                .recordExceptions(BankUnavailableException.class, BankTimeoutException.class)
                .build();
        this.breaker = CircuitBreaker.of("bank", config);
    }

    /** Runs the bank interaction, or fails immediately with BankUnavailableException when the breaker is open. */
    public <T> T call(Supplier<T> bankInteraction) {
        try {
            return breaker.executeSupplier(bankInteraction);
        } catch (CallNotPermittedException e) {
            throw new BankUnavailableException("Circuit breaker is open; bank not called");
        }
    }

    public CircuitBreaker.State state() {
        return breaker.getState();
    }

    /** Used by tests to start each scenario from a closed breaker. */
    public void reset() {
        breaker.reset();
    }

    public Map<String, Object> snapshot() {
        CircuitBreaker.Metrics m = breaker.getMetrics();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", breaker.getName());
        out.put("state", breaker.getState().name());
        out.put("failureRate", m.getFailureRate());
        out.put("bufferedCalls", m.getNumberOfBufferedCalls());
        out.put("failedCalls", m.getNumberOfFailedCalls());
        out.put("notPermittedCalls", m.getNumberOfNotPermittedCalls());
        return out;
    }
}
