package com.example.fd.fakebank;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

/** In-memory "bank ledger". Used only by the fake bank controller (and read by tests). */
@Service
public class FakeBankService {

    private static final long FIRST_FD_NUMBER = 9_000_001_000L;

    private final ConcurrentMap<String, FakeBankTransaction> ledger = new ConcurrentHashMap<>();
    private final AtomicLong fdCounter = new AtomicLong(FIRST_FD_NUMBER);
    private final AtomicInteger createCalls = new AtomicInteger();
    private final AtomicInteger statusCalls = new AtomicInteger();

    public boolean exists(String transactionRef) {
        return ledger.containsKey(transactionRef);
    }

    /** Atomic: returns false if the reference was already recorded. */
    public boolean record(FakeBankTransaction tx) {
        return ledger.putIfAbsent(tx.transactionRef(), tx) == null;
    }

    public Optional<FakeBankTransaction> find(String transactionRef) {
        return Optional.ofNullable(ledger.get(transactionRef));
    }

    public String nextFdAccountNumber() {
        return "FD" + fdCounter.incrementAndGet();
    }

    // ---- call counters: let tests prove "the bank's create was not called again" ----

    public void countCreateCall() {
        createCalls.incrementAndGet();
    }

    public void countStatusCall() {
        statusCalls.incrementAndGet();
    }

    public int createCalls() {
        return createCalls.get();
    }

    public int statusCalls() {
        return statusCalls.get();
    }

    public int totalCalls() {
        return createCalls.get() + statusCalls.get();
    }

    public int recordedTransactions() {
        return ledger.size();
    }

    public long openedFds() {
        return ledger.values().stream().filter(t -> "SUCCESS".equals(t.status())).count();
    }

    public void reset() {
        ledger.clear();
        fdCounter.set(FIRST_FD_NUMBER);
        createCalls.set(0);
        statusCalls.set(0);
    }
}
