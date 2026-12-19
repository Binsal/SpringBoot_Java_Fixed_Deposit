package com.example.fd.service;

import com.example.fd.config.DepositProperties;
import com.example.fd.dto.CreateDepositRequest;
import com.example.fd.dto.FieldError;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Produces at most ONE error per field. Error messages never echo the submitted value. */
@Component
public class DepositRequestValidator {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String CLIENT_ID_HEADER = "X-Client-Id";

    private static final Pattern ACCOUNT = Pattern.compile("^\\d{9,18}$");

    private final DepositProperties props;

    public DepositRequestValidator(DepositProperties props) {
        this.props = props;
    }

    public List<FieldError> validate(String clientId, String idempotencyKey, CreateDepositRequest body) {
        List<FieldError> errors = new ArrayList<>();

        if (isBlank(idempotencyKey)) {
            errors.add(new FieldError(IDEMPOTENCY_KEY_HEADER, "Header is required"));
        }
        if (isBlank(clientId)) {
            errors.add(new FieldError(CLIENT_ID_HEADER, "Header is required"));
        }

        String customerRef = body == null ? null : body.customerRef();
        String sourceAccount = body == null ? null : body.sourceAccount();
        BigDecimal amount = body == null ? null : body.amount();
        Integer tenure = body == null ? null : body.tenureMonths();

        if (isBlank(customerRef)) {
            errors.add(new FieldError("customerRef", "customerRef is required"));
        }

        if (isBlank(sourceAccount)) {
            errors.add(new FieldError("sourceAccount", "sourceAccount is required"));
        } else if (!ACCOUNT.matcher(sourceAccount).matches()) {
            errors.add(new FieldError("sourceAccount", "sourceAccount must be 9 to 18 digits"));
        }

        if (amount == null) {
            errors.add(new FieldError("amount", "amount is required"));
        } else {
            try {
                long value = amount.longValueExact();   // throws if it has a fraction or does not fit a long
                if (value < props.minAmount()) {
                    errors.add(new FieldError("amount", "amount must be at least " + props.minAmount()));
                }
            } catch (ArithmeticException e) {
                errors.add(new FieldError("amount", "amount must be a whole number"));
            }
        }

        if (tenure == null) {
            errors.add(new FieldError("tenureMonths", "tenureMonths is required"));
        } else if (tenure < 6 || tenure > 60) {
            errors.add(new FieldError("tenureMonths", "tenureMonths must be between 6 and 60"));
        }

        return errors;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
