package com.finpay.service;

import com.finpay.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** audit_logs accepts inserts and reads, and rejects every attempt to change or remove history. */
class AuditLogImmutabilityTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private AuditService auditService;
    @Autowired
    private JdbcTemplate jdbc;

    private String newAuditRow(String marker) {
        auditService.logAction(marker, "Test", null, null, "original", "details");
        return jdbc.queryForObject("SELECT id FROM audit_logs WHERE action = ?", String.class, marker);
    }

    private String marker() {
        return "IT_APPEND_" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void appendingStillWorks() {
        String marker = marker();
        String id = newAuditRow(marker);

        assertThat(id).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT new_value FROM audit_logs WHERE id = ?", String.class, id))
                .isEqualTo("original");
    }

    @Test
    void anEntryCannotBeUpdated() {
        String id = newAuditRow(marker());

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_logs SET new_value = 'forged' WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");

        assertThat(jdbc.queryForObject("SELECT new_value FROM audit_logs WHERE id = ?", String.class, id))
                .isEqualTo("original");
    }

    @Test
    void anEntryCannotBeDeleted() {
        String id = newAuditRow(marker());

        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_logs WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE id = ?", Long.class, id))
                .isEqualTo(1);
    }

    @Test
    void theTableCannotBeTruncated() {
        String id = newAuditRow(marker());

        assertThatThrownBy(() -> jdbc.execute("TRUNCATE TABLE audit_logs"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE id = ?", Long.class, id))
                .isEqualTo(1);
    }
}
