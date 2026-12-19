package com.example.fd;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.fd.util.TransactionRefGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.ResponseEntity;

/** One test per row of the scenario table in the assignment. */
@ExtendWith(OutputCaptureExtension.class)
class DepositScenariosTest extends AbstractIntegrationTest {

    // 1 ------------------------------------------------------------------------------------
    @Test
    void scenario1_validRequest_returnsSuccessWithFdNumberAndMaskedAccount() {
        ResponseEntity<JsonNode> response = post("key-1", 25000);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode json = response.getBody();
        assertThat(json.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(json.get("fdAccountNumber").asText()).startsWith("FD");
        assertThat(json.get("reasonCode").isNull()).isTrue();
        assertThat(json.get("maskedSourceAccount").asText()).isEqualTo("XXXXXXXX7890");
        assertThat(json.get("transactionRef").asText())
                .hasSize(20)
                .isEqualTo(TransactionRefGenerator.generate(CLIENT, "key-1"));
        assertThat(fakeBank.openedFds()).isEqualTo(1);
    }

    // 2 ------------------------------------------------------------------------------------
    @Test
    void scenario2_sameKeyAgain_returnsSameResult_andBankCreateIsNotCalledAgain() {
        ResponseEntity<JsonNode> first = post("key-2", 25000);
        ResponseEntity<JsonNode> second = post("key-2", 25000);

        assertThat(first.getStatusCode().value()).isEqualTo(200);
        assertThat(second.getStatusCode().value()).isEqualTo(200);
        assertThat(second.getBody().get("status").asText()).isEqualTo("SUCCESS");
        assertThat(second.getBody().get("fdAccountNumber").asText())
                .isEqualTo(first.getBody().get("fdAccountNumber").asText());
        assertThat(fakeBank.createCalls()).isEqualTo(1);
        assertThat(fakeBank.openedFds()).isEqualTo(1);
    }

    // 3 ------------------------------------------------------------------------------------
    @Test
    void scenario3_insufficientFunds_isFailed_andRetryReturnsSameResult() {
        ResponseEntity<JsonNode> first = post("key-3", 13);
        ResponseEntity<JsonNode> retry = post("key-3", 13);

        for (ResponseEntity<JsonNode> r : List.of(first, retry)) {
            assertThat(r.getStatusCode().value()).isEqualTo(200);
            assertThat(r.getBody().get("status").asText()).isEqualTo("FAILED");
            assertThat(r.getBody().get("reasonCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
            assertThat(r.getBody().get("fdAccountNumber").isNull()).isTrue();
        }
        assertThat(fakeBank.createCalls()).isEqualTo(1);
    }

    // 4 ------------------------------------------------------------------------------------
    @Test
    void scenario4_slowBank_returns202Pending_withTransactionRef() {
        ResponseEntity<JsonNode> response = post("key-4", 999);

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody().get("status").asText()).isEqualTo("PENDING");
        assertThat(response.getBody().get("transactionRef").asText())
                .isEqualTo(TransactionRefGenerator.generate(CLIENT, "key-4"));
        assertThat(response.getBody().get("maskedSourceAccount").asText()).isEqualTo("XXXXXXXX7890");
        assertThat(fakeBank.createCalls()).as("create is never retried automatically").isEqualTo(1);
    }

    // 5 ------------------------------------------------------------------------------------
    @Test
    void scenario5_retryAfterTimeout_findsResultThroughStatusApi_noSecondFd() {
        ResponseEntity<JsonNode> first = post("key-5", 999);
        assertThat(first.getStatusCode().value()).isEqualTo(202);

        ResponseEntity<JsonNode> retry = post("key-5", 999);

        assertThat(retry.getStatusCode().value()).isEqualTo(200);
        assertThat(retry.getBody().get("status").asText()).isEqualTo("SUCCESS");
        assertThat(retry.getBody().get("fdAccountNumber").asText()).startsWith("FD");
        assertThat(retry.getBody().get("transactionRef").asText())
                .isEqualTo(first.getBody().get("transactionRef").asText());
        assertThat(fakeBank.createCalls()).as("the retry only asked the status API").isEqualTo(1);
        assertThat(fakeBank.openedFds()).as("no second FD").isEqualTo(1);
    }

    // 6 ------------------------------------------------------------------------------------
    @Test
    void scenario6_bankDown_returns503BankUnavailable_soft() {
        ResponseEntity<JsonNode> response = post("key-6", 500);

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        JsonNode json = response.getBody();
        assertThat(json.get("reasonCode").asText()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(json.get("rejectType").asText()).isEqualTo("SOFT");
        assertThat(json.get("transactionRef").asText()).isEqualTo(TransactionRefGenerator.generate(CLIENT, "key-6"));
        assertThat(json.get("errors").isArray()).isTrue();
        assertThat(fakeBank.createCalls()).as("create is never retried automatically").isEqualTo(1);
    }

    // 7 ------------------------------------------------------------------------------------
    @Test
    void scenario7_afterFiveBankFailuresInARow_nextRequestIs503WithoutCallingTheBank() {
        for (int i = 1; i <= 5; i++) {
            ResponseEntity<JsonNode> r = post("down-" + i, 500);
            assertThat(r.getStatusCode().value()).isEqualTo(503);
        }
        assertThat(breaker.state()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsBefore = fakeBank.totalCalls();

        ResponseEntity<JsonNode> sixth = post("down-6", 25000);   // would succeed if the bank were called

        assertThat(sixth.getStatusCode().value()).isEqualTo(503);
        assertThat(sixth.getBody().get("reasonCode").asText()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(sixth.getBody().get("rejectType").asText()).isEqualTo("SOFT");
        assertThat(fakeBank.totalCalls()).as("bank not called while the breaker is open").isEqualTo(callsBefore);
    }

    // 8 ------------------------------------------------------------------------------------
    @Test
    void scenario8_invalidInput_returns400WithFieldErrors_hard() {
        Map<String, Object> body = body(25000);
        body.put("tenureMonths", 3);

        ResponseEntity<JsonNode> response = post("key-8", CLIENT, body);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        JsonNode json = response.getBody();
        assertThat(json.get("rejectType").asText()).isEqualTo("HARD");
        assertThat(json.get("errors").size()).isEqualTo(1);
        assertThat(json.get("errors").get(0).get("field").asText()).isEqualTo("tenureMonths");
        assertThat(fakeBank.totalCalls()).as("invalid input never reaches the bank").isZero();
    }

    @Test
    void scenario8b_everyInvalidField_getsExactlyOneError() {
        Map<String, Object> body = new HashMap<>();
        body.put("sourceAccount", "12345");       // too short
        body.put("amount", 5);                    // below minimum
        body.put("tenureMonths", 61);             // above maximum
        // customerRef missing

        ResponseEntity<JsonNode> response = post("key-8b", CLIENT, body);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        Set<String> fields = new HashSet<>();
        response.getBody().get("errors").forEach(e -> fields.add(e.get("field").asText()));
        assertThat(response.getBody().get("errors").size()).isEqualTo(4);
        assertThat(fields).containsExactlyInAnyOrder("customerRef", "sourceAccount", "amount", "tenureMonths");
    }

    @Test
    void scenario8c_amountMustBeWholeNumber() {
        Map<String, Object> body = body(25000);
        body.put("amount", 25000.5);

        ResponseEntity<JsonNode> response = post("key-8c", CLIENT, body);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().get("errors").get(0).get("field").asText()).isEqualTo("amount");
    }

    // 9 ------------------------------------------------------------------------------------
    @Test
    void scenario9_missingIdempotencyKey_returns400() {
        ResponseEntity<JsonNode> response = post(null, CLIENT, body(25000));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().get("errors").get(0).get("field").asText()).isEqualTo("Idempotency-Key");
        assertThat(response.getBody().get("rejectType").asText()).isEqualTo("HARD");
        assertThat(fakeBank.totalCalls()).isZero();
    }

    @Test
    void scenario9b_missingClientId_returns400() {
        ResponseEntity<JsonNode> response = post("key-9b", null, body(25000));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().get("errors").get(0).get("field").asText()).isEqualTo("X-Client-Id");
    }

    // 10 -----------------------------------------------------------------------------------
    @Test
    void scenario10_statusOfUnknownReference_returns404() {
        ResponseEntity<JsonNode> response = get("FD0000000000000000ab");

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody().get("reasonCode").asText()).isEqualTo("DEPOSIT_NOT_FOUND");
        assertThat(response.getBody().get("rejectType").asText()).isEqualTo("HARD");
    }

    @Test
    void statusApi_returnsKnownDeposit() {
        String ref = post("key-get", 25000).getBody().get("transactionRef").asText();

        ResponseEntity<JsonNode> response = get(ref);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().get("status").asText()).isEqualTo("SUCCESS");
        assertThat(response.getBody().get("fdAccountNumber").asText()).startsWith("FD");
    }

    // 11 -----------------------------------------------------------------------------------
    @Test
    void scenario11_logsNeverContainTheFullAccountNumber(CapturedOutput output) {
        post("key-11a", 25000);                 // success
        post("key-11b", 13);                    // business failure
        post("key-11c", 500);                   // bank down
        Map<String, Object> invalid = body(25000);
        invalid.put("tenureMonths", 3);
        post("key-11d", CLIENT, invalid);       // validation error
        post("key-11e", 999);                   // timeout

        assertThat(output.getAll()).contains("transactionRef=");   // we do log one line per request
        assertThat(output.getAll()).contains("durationMs=");
        assertThat(output.getAll()).doesNotContain(ACCOUNT);
    }
}
