package com.finpay.repository;

import com.finpay.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, String> {

    List<AuditLog> findByUserIdOrderByCreatedAtDesc(String userId);

    List<AuditLog> findByUserIdAndAction(String userId, String action);

    /** Everything one request wrote to the trail; the ID is the one in its log lines and X-Correlation-ID. */
    List<AuditLog> findByCorrelationIdOrderByCreatedAtAsc(String correlationId);

    @Query("SELECT a FROM AuditLog a WHERE a.createdAt BETWEEN :start AND :end")
    List<AuditLog> findByDateRange(@Param("start") Instant start, @Param("end") Instant end);
}