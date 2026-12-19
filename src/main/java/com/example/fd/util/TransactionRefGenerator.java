package com.example.fd.util;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Deterministic bank reference: the same caller + key always yields the same reference,
 * which is what lets us stay stateless.
 *
 * "FD" + first 18 hex chars of the name-based (v3) UUID of  clientId + ":" + idempotencyKey  = 20 chars.
 */
public final class TransactionRefGenerator {

    private TransactionRefGenerator() {
    }

    public static String generate(String clientId, String idempotencyKey) {
        String name = clientId + ":" + idempotencyKey;
        UUID uuid = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        String hex = uuid.toString().replace("-", "");
        return "FD" + hex.substring(0, 18);
    }
}
