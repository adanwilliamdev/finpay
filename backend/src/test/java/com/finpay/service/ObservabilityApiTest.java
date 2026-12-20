package com.finpay.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finpay.entity.AuditLog;
import com.finpay.observability.CorrelationId;
import com.finpay.repository.AuditLogRepository;
import com.finpay.security.AuthCookies;
import com.finpay.support.AbstractPostgresIntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Observability end to end: the correlation ID reaches the response and audit_logs, rejected money
 * movements are counted by reason, and /actuator/prometheus serves the business metrics. Metrics
 * export is switched on explicitly: @SpringBootTest turns it off by default.
 */
@AutoConfigureMockMvc
@AutoConfigureObservability
class ObservabilityApiTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private MeterRegistry meters;

    private record Session(String token, String walletId) {
    }

    private Session register() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "fullName", "Observability Tester",
                "email", "obs-" + UUID.randomUUID() + "@example.com",
                "password", "Str0ng@Pass"));
        MvcResult result = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        String token = result.getResponse().getCookie(AuthCookies.ACCESS_COOKIE).getValue();
        String userId = objectMapper.readTree(result.getResponse().getContentAsString()).get("userId").asText();

        MvcResult wallet = mockMvc.perform(get("/wallets/user/" + userId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(wallet.getResponse().getContentAsString());
        return new Session(token, json.get("id").asText());
    }

    private MvcResult postJson(Session session, String path, Map<String, Object> payload, String correlationId)
            throws Exception {
        var request = post(path)
                .header("Authorization", "Bearer " + session.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload));
        if (correlationId != null) {
            request.header(CorrelationId.HEADER, correlationId);
        }
        return mockMvc.perform(request).andReturn();
    }

    private double count(String name, String... tags) {
        return meters.get(name).tags(tags).counter().count();
    }

    @Test
    void theCorrelationIdIsEchoedAndStoredInTheAuditTrail() throws Exception {
        Session session = register();
        String correlationId = "it-" + UUID.randomUUID();

        MvcResult result = postJson(session, "/transactions/deposit",
                Map.of("walletId", session.walletId(), "amount", new BigDecimal("25.00")), correlationId);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getHeader(CorrelationId.HEADER)).isEqualTo(correlationId);

        List<AuditLog> entries = auditLogRepository.findByCorrelationIdOrderByCreatedAtAsc(correlationId);
        assertThat(entries).extracting(AuditLog::getAction).contains("DEPOSIT");
    }

    @Test
    void aRequestWithoutAnIdGetsOneAndTheAuditEntryCarriesIt() throws Exception {
        Session session = register();

        MvcResult result = postJson(session, "/transactions/deposit",
                Map.of("walletId", session.walletId(), "amount", new BigDecimal("5.00")), null);

        String generated = result.getResponse().getHeader(CorrelationId.HEADER);
        assertThat(generated).isNotBlank();
        assertThat(auditLogRepository.findByCorrelationIdOrderByCreatedAtAsc(generated))
                .extracting(AuditLog::getAction).contains("DEPOSIT");
    }

    @Test
    void aRejectedWithdrawalIsCountedByReasonAndAuditedWithTheSameId() throws Exception {
        Session session = register(); // empty wallet
        String correlationId = "it-" + UUID.randomUUID();
        double rejectedBefore = count("finpay.transactions.rejected",
                "type", "WITHDRAWAL", "reason", "insufficient_balance");
        double completedBefore = count("finpay.transactions.completed", "type", "WITHDRAWAL");

        MvcResult result = postJson(session, "/transactions/withdraw",
                Map.of("walletId", session.walletId(), "amount", new BigDecimal("10.00")), correlationId);

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(count("finpay.transactions.rejected", "type", "WITHDRAWAL", "reason", "insufficient_balance"))
                .isEqualTo(rejectedBefore + 1);
        assertThat(count("finpay.transactions.completed", "type", "WITHDRAWAL")).isEqualTo(completedBefore);
        assertThat(auditLogRepository.findByCorrelationIdOrderByCreatedAtAsc(correlationId))
                .extracting(AuditLog::getAction).contains("WITHDRAWAL_FAILED");
    }

    @Test
    void aCompletedDepositIsCountedAndTimed() throws Exception {
        Session session = register();
        double before = count("finpay.transactions.completed", "type", "DEPOSIT");

        postJson(session, "/transactions/deposit",
                Map.of("walletId", session.walletId(), "amount", new BigDecimal("1.00")), null);

        assertThat(count("finpay.transactions.completed", "type", "DEPOSIT")).isEqualTo(before + 1);
        assertThat(meters.get("finpay.money.movement.duration")
                .tags("type", "DEPOSIT", "outcome", "completed").timer().count()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void aFailedLoginIsCountedAsBadCredentials() throws Exception {
        double before = count("finpay.auth.login.attempts", "outcome", "bad_credentials");

        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "nobody-" + UUID.randomUUID() + "@example.com", "password", "wrong"))))
                .andExpect(status().isUnauthorized());

        assertThat(count("finpay.auth.login.attempts", "outcome", "bad_credentials")).isEqualTo(before + 1);
    }

    @Test
    void prometheusServesTheBusinessMetricsWithoutAuthentication() throws Exception {
        // http_server_requests_seconds is only registered once a request has COMPLETED; the scrape below
        // is still in flight while it is rendered. Without an earlier request this test passes or fails
        // depending on which test class method happens to run first, so complete one scrape first.
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk()).andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .contains("finpay_transactions_rejected_total")
                .contains("finpay_transactions_completed_total")
                .contains("finpay_auth_lockouts_total")
                .contains("finpay_auth_refresh_token_reuse_detected_total")
                .contains("http_server_requests_seconds");
    }
}
