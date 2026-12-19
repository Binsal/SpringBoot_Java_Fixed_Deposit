package com.example.fd.controller;

import com.example.fd.dto.CreateDepositRequest;
import com.example.fd.dto.DepositResponse;
import com.example.fd.dto.DepositStatus;
import com.example.fd.dto.FieldError;
import com.example.fd.exception.ApiException;
import com.example.fd.service.DepositRequestValidator;
import com.example.fd.service.DepositService;
import com.example.fd.util.TransactionRefGenerator;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.fd.web.RequestLog;

@RestController
@RequestMapping("/v1/deposits")
public class DepositController {

    private final DepositService service;
    private final DepositRequestValidator validator;

    public DepositController(DepositService service, DepositRequestValidator validator) {
        this.service = service;
        this.validator = validator;
    }

    @PostMapping
    public ResponseEntity<DepositResponse> create(
            @RequestHeader(value = DepositRequestValidator.IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @RequestHeader(value = DepositRequestValidator.CLIENT_ID_HEADER, required = false) String clientId,
            @RequestBody CreateDepositRequest body,
            HttpServletRequest http) {

        List<FieldError> errors = validator.validate(clientId, idempotencyKey, body);
        if (!errors.isEmpty()) {
            boolean canDeriveRef = clientId != null && !clientId.isBlank()
                    && idempotencyKey != null && !idempotencyKey.isBlank();
            String ref = canDeriveRef ? TransactionRefGenerator.generate(clientId, idempotencyKey) : null;
            throw ApiException.validation(ref, errors);
        }

        DepositResponse response = service.createDeposit(clientId, idempotencyKey, body);
        RequestLog.record(http, response.transactionRef(), response.status().name());

        HttpStatus httpStatus = response.status() == DepositStatus.PENDING ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(httpStatus).body(response);
    }

    @GetMapping("/{transactionRef}")
    public ResponseEntity<DepositResponse> get(@PathVariable String transactionRef, HttpServletRequest http) {
        DepositResponse response = service.getDeposit(transactionRef);
        RequestLog.record(http, response.transactionRef(), response.status().name());
        return ResponseEntity.ok(response);
    }
}
