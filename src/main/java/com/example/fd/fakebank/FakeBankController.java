package com.example.fd.fakebank;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stand-in for the real bank. Lives in its own package and is reached over HTTP only.
 *
 * Test triggers (by amount):
 *   13  -> business rejection: 200 FAILED / INSUFFICIENT_FUNDS (recorded)
 *   500 -> bank down: 503, nothing recorded
 *   999 -> slow: records SUCCESS first, then waits before answering
 *   any other -> normal success
 */
@RestController
@RequestMapping("/fake-bank")
public class FakeBankController {

    private static final Logger log = LoggerFactory.getLogger(FakeBankController.class);

    private final FakeBankService bank;
    private final FakeBankProperties props;

    public FakeBankController(FakeBankService bank, FakeBankProperties props) {
        this.bank = bank;
        this.props = props;
    }

    @PostMapping("/fd")
    public ResponseEntity<?> createFd(@RequestBody FakeBankCreateRequest request) throws InterruptedException {
        bank.countCreateCall();
        String ref = request.transactionRef();
        log.debug("fake-bank create ref={} amount={}", ref, request.amount());   // never the account

        if (ref == null || ref.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("code", "INVALID_REQUEST"));
        }
        if (bank.exists(ref)) {
            return duplicate();
        }
        if (request.amount() == 500) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("code", "BANK_DOWN"));
        }

        FakeBankTransaction tx = request.amount() == 13
                ? new FakeBankTransaction(ref, "FAILED", null, "INSUFFICIENT_FUNDS")
                : new FakeBankTransaction(ref, "SUCCESS", bank.nextFdAccountNumber(), null);

        if (!bank.record(tx)) {            // two requests raced; the loser must not open anything
            return duplicate();
        }

        if (request.amount() == 999) {     // already recorded above, now be slow about answering
            Thread.sleep(props.slowDelay().toMillis());
        }
        return ResponseEntity.ok(tx);
    }

    @GetMapping("/transactions/{transactionRef}")
    public ResponseEntity<?> status(@PathVariable String transactionRef) {
        bank.countStatusCall();
        return bank.find(transactionRef)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("code", "NOT_FOUND")));
    }

    private static ResponseEntity<?> duplicate() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("code", "DUPLICATE_TRANSACTION"));
    }
}
