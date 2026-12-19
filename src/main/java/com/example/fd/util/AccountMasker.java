package com.example.fd.util;

public final class AccountMasker {

    private AccountMasker() {
    }

    /** "501234567890" -> "XXXXXXXX7890". Only the last 4 digits ever leave the service. */
    public static String mask(String account) {
        if (account == null) {
            return null;
        }
        int keep = 4;
        if (account.length() <= keep) {
            return "X".repeat(account.length());
        }
        return "X".repeat(account.length() - keep) + account.substring(account.length() - keep);
    }
}
