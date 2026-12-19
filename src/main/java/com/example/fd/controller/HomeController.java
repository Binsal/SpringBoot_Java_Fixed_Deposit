package com.example.fd.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HomeController {

    @GetMapping("/")
    public Map<String, String> home() {
        return Map.of(
                "service", "fd-service",
                "status", "UP",
                "createDeposit", "POST /v1/deposits",
                "depositStatus", "GET /v1/deposits/{transactionRef}",
                "circuitBreaker", "GET /actuator/bankcircuitbreaker");
    }
}