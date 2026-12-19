package com.example.fd;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.fd.config.DepositProperties;
import com.example.fd.dto.CreateDepositRequest;
import com.example.fd.dto.FieldError;
import com.example.fd.service.DepositRequestValidator;
import com.example.fd.util.AccountMasker;
import com.example.fd.util.TransactionRefGenerator;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class UnitTests {

    @Test
    void transactionRef_is20Chars_startsWithFD_andIsDeterministic() {
        String a = TransactionRefGenerator.generate("novio", "abc");
        String b = TransactionRefGenerator.generate("novio", "abc");

        assertThat(a).isEqualTo(b).hasSize(20).startsWith("FD").matches("FD[0-9a-f]{18}");
    }

    @Test
    void transactionRef_differsByClientAndByKey() {
        String base = TransactionRefGenerator.generate("novio", "abc");

        assertThat(TransactionRefGenerator.generate("other", "abc")).isNotEqualTo(base);
        assertThat(TransactionRefGenerator.generate("novio", "abd")).isNotEqualTo(base);
    }

    @Test
    void accountMask_keepsOnlyLastFourDigits() {
        assertThat(AccountMasker.mask("501234567890")).isEqualTo("XXXXXXXX7890");
        assertThat(AccountMasker.mask("123456789")).isEqualTo("XXXXX6789");
        assertThat(AccountMasker.mask(null)).isNull();
    }

    @Test
    void requestToString_doesNotLeakAccount() {
        CreateDepositRequest r = new CreateDepositRequest("C1", "501234567890", BigDecimal.TEN, 12);
        assertThat(r.toString()).doesNotContain("501234567890");
    }

    @Test
    void validator_minimumAmountComesFromConfiguration() {
        DepositRequestValidator validator = new DepositRequestValidator(new DepositProperties(100));

        List<FieldError> errors = validator.validate("novio", "k",
                new CreateDepositRequest("C1", "501234567890", BigDecimal.valueOf(50), 12));

        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).field()).isEqualTo("amount");
        assertThat(errors.get(0).message()).contains("100");
    }

    @Test
    void validator_acceptsAWholeNumberWrittenWithTrailingZeros() {
        DepositRequestValidator validator = new DepositRequestValidator(new DepositProperties(10));

        List<FieldError> errors = validator.validate("novio", "k",
                new CreateDepositRequest("C1", "501234567890", new BigDecimal("25000.00"), 12));

        assertThat(errors).isEmpty();
    }
}
