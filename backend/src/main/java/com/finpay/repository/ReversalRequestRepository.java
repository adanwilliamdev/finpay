package com.finpay.repository;

import com.finpay.entity.ReversalRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReversalRequestRepository extends JpaRepository<ReversalRequest, String> {

    Optional<ReversalRequest> findByTransactionId(String transactionId);

    List<ReversalRequest> findByTransactionIdIn(Collection<String> transactionIds);
}
