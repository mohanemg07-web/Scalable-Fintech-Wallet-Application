package com.wallet.repository;

import com.wallet.model.Transaction;
import com.wallet.model.TransactionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    @Query("SELECT t FROM Transaction t WHERE t.senderId = :accountId OR t.receiverId = :accountId ORDER BY t.createdAt DESC")
    Page<Transaction> findByAccount(@Param("accountId") UUID accountId, Pageable pageable);

    Page<Transaction> findByStatus(TransactionStatus status, Pageable pageable);

    @Query("SELECT COALESCE(AVG(t.amount), 0) FROM Transaction t WHERE t.senderId = :senderId AND t.createdAt > :since AND t.status = com.wallet.model.TransactionStatus.COMPLETED")
    BigDecimal averageAmountForSenderSince(@Param("senderId") UUID senderId, @Param("since") OffsetDateTime since);
}
