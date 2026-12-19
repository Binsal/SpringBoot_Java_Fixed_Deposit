package com.example.fd.service;

import com.example.fd.connector.BankCircuitBreaker;
import com.example.fd.connector.BankConnector;
import com.example.fd.connector.BankFdRequest;
import com.example.fd.connector.BankTransactionResponse;
import com.example.fd.dto.CreateDepositRequest;
import com.example.fd.dto.DepositResponse;
import com.example.fd.dto.DepositStatus;
import com.example.fd.exception.ApiException;
import com.example.fd.exception.BankCreateTimeoutException;
import com.example.fd.exception.BankDuplicateTransactionException;
import com.example.fd.exception.BankTimeoutException;
import com.example.fd.exception.BankUnavailableException;
import com.example.fd.util.AccountMasker;
import com.example.fd.util.TransactionRefGenerator;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Stateless. The bank's records are the only source of truth.
 *
 * Flow of POST /v1/deposits (first call and every retry take the same path):
 *   1. ref = deterministic(clientId, idempotencyKey)
 *   2. ask the bank's status API about ref
 *        found      -> return that result, DO NOT call create
 *        not found  -> call create exactly once
 *   3. create timed out -> 202 PENDING (caller checks later); never retried here
 */
@Service
public class DepositService {

    private final BankConnector bank;
    private final BankCircuitBreaker circuitBreaker;

    public DepositService(BankConnector bank, BankCircuitBreaker circuitBreaker) {
        this.bank = bank;
        this.circuitBreaker = circuitBreaker;
    }

    public DepositResponse createDeposit(String clientId, String idempotencyKey, CreateDepositRequest request) {
        String ref = TransactionRefGenerator.generate(clientId, idempotencyKey);
        String maskedAccount = AccountMasker.mask(request.sourceAccount());

        try {
            return circuitBreaker.call(() -> checkThenCreate(ref, request, maskedAccount));
        } catch (BankCreateTimeoutException e) {
            // Must be caught before BankTimeoutException (its parent).
            return DepositResponse.pending(ref, maskedAccount);
        } catch (BankUnavailableException | BankTimeoutException e) {
            // Status check timed out / bank down / breaker open. Nothing was sent that could move money.
            throw ApiException.bankUnavailable(ref);
        }
    }

    public DepositResponse getDeposit(String transactionRef) {
        Optional<BankTransactionResponse> found;
        try {
            found = circuitBreaker.call(() -> bank.findTransaction(transactionRef));
        } catch (BankUnavailableException | BankTimeoutException e) {
            throw ApiException.bankUnavailable(transactionRef);
        }
        // The bank does not return the source account, and we store nothing, so it cannot be shown here.
        return found.map(tx -> toResponse(tx, null))
                .orElseThrow(() -> ApiException.notFound(transactionRef));
    }

    // ---------------------------------------------------------------------------------------

    private DepositResponse checkThenCreate(String ref, CreateDepositRequest request, String maskedAccount) {
        Optional<BankTransactionResponse> existing = bank.findTransaction(ref);
        if (existing.isPresent()) {
            return toResponse(existing.get(), maskedAccount);
        }

        BankFdRequest bankRequest = new BankFdRequest(
                ref,
                request.customerRef(),
                request.sourceAccount(),
                request.amount().longValueExact(),
                request.tenureMonths());

        try {
            return toResponse(bank.createFd(bankRequest), maskedAccount);
        } catch (BankDuplicateTransactionException e) {
            // Lost a race with another request for the same key: the bank already has it. Ask, don't guess.
            return bank.findTransaction(ref)
                    .map(tx -> toResponse(tx, maskedAccount))
                    .orElseGet(() -> DepositResponse.pending(ref, maskedAccount));
        }
    }

    private static DepositResponse toResponse(BankTransactionResponse tx, String maskedAccount) {
        String status = tx.status() == null ? "" : tx.status().toUpperCase();
        return switch (status) {
            case "SUCCESS" -> new DepositResponse(tx.transactionRef(), DepositStatus.SUCCESS,
                    tx.fdAccountNumber(), null, maskedAccount);
            case "FAILED" -> new DepositResponse(tx.transactionRef(), DepositStatus.FAILED,
                    null, tx.reason() == null ? "BANK_REJECTED" : tx.reason(), maskedAccount);
            // Anything we do not recognise is treated as "not final yet": safest for the caller.
            default -> DepositResponse.pending(tx.transactionRef(), maskedAccount);
        };
    }
}
