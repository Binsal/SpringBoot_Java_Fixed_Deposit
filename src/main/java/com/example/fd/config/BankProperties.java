package com.example.fd.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Everything about how we talk to the bank. All values come from configuration. */
@ConfigurationProperties(prefix = "bank")
public record BankProperties(
        @DefaultValue("http://localhost:8080/fake-bank") String baseUrl,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("2s") Duration readTimeout,
        @DefaultValue Breaker circuitBreaker) {

    public record Breaker(
            @DefaultValue("5") int failureThreshold,
            @DefaultValue("30s") Duration openDuration) {
    }
}
