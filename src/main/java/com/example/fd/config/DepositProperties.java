package com.example.fd.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "deposit")
public record DepositProperties(@DefaultValue("10") long minAmount) {
}
