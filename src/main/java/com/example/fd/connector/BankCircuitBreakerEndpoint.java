package com.example.fd.connector;

import java.util.Map;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

/** Bonus: GET /actuator/bankcircuitbreaker shows the breaker state. */
@Component
@Endpoint(id = "bankcircuitbreaker")
public class BankCircuitBreakerEndpoint {

    private final BankCircuitBreaker breaker;

    public BankCircuitBreakerEndpoint(BankCircuitBreaker breaker) {
        this.breaker = breaker;
    }

    @ReadOperation
    public Map<String, Object> state() {
        return breaker.snapshot();
    }
}
