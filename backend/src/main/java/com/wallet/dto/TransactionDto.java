package com.wallet.dto;

import com.wallet.model.Transaction;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TransactionDto(
        UUID id,
        UUID senderId,
        UUID receiverId,
        BigDecimal amount,
        String currency,
        String description,
        String status,
        Double fraudScore,
        String fraudReason,
        Boolean reviewed,
        BigDecimal originalAmount,
        String originalCurrency,
        BigDecimal convertedAmount,
        String convertedCurrency,
        BigDecimal exchangeRate,
        OffsetDateTime createdAt
) {
    public static TransactionDto from(Transaction t) {
        return new TransactionDto(
                t.getId(),
                t.getSenderId(),
                t.getReceiverId(),
                t.getAmount(),
                t.getCurrency(),
                t.getDescription(),
                t.getStatus().name(),
                t.getFraudScore(),
                t.getFraudReason(),
                t.getReviewed(),
                t.getOriginalAmount(),
                t.getOriginalCurrency(),
                t.getConvertedAmount(),
                t.getConvertedCurrency(),
                t.getExchangeRate(),
                t.getCreatedAt()
        );
    }
}
