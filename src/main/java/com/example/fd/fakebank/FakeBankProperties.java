package com.example.fd.fakebank;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "fake-bank")
public record FakeBankProperties(@DefaultValue("5s") Duration slowDelay) {
}
