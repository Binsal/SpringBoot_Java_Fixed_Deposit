package com.example.fd.dto;

import com.example.fd.util.AccountMasker;
import java.math.BigDecimal;

/**
 * Body of POST /v1/deposits. Fields are deliberately loose types (BigDecimal / Integer)
 * so that validation can report "must be a whole number" instead of Jackson failing.
 */
public record CreateDepositRequest(
        String customerRef,
        String sourceAccount,
        BigDecimal amount,
        Integer tenureMonths) {

    /** Safety net: even if someone logs this object, the account stays masked. */
    @Override
    public String toString() {
        return "CreateDepositRequest[customerRef=" + customerRef
                + ", sourceAccount=" + AccountMasker.mask(sourceAccount)
                + ", amount=" + amount
                + ", tenureMonths=" + tenureMonths + "]";
    }
}
