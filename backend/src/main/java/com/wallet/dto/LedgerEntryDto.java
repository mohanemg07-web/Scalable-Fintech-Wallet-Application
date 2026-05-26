package com.wallet.dto;

import com.wallet.model.LedgerEntry;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LedgerEntryDto(
        UUID id,
        UUID transactionId,
        UUID accountId,
        String direction,
        BigDecimal amount,
        BigDecimal balanceAfter,
        OffsetDateTime createdAt
) {
    public static LedgerEntryDto from(LedgerEntry e) {
        return new LedgerEntryDto(
                e.getId(),
                e.getTransactionId(),
                e.getAccountId(),
                e.getDirection().name(),
                e.getAmount(),
                e.getBalanceAfter(),
                e.getCreatedAt()
        );
    }
}
