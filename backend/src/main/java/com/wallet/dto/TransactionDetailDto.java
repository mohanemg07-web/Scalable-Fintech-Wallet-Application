package com.wallet.dto;

import java.util.List;

public record TransactionDetailDto(
        TransactionDto transaction,
        List<LedgerEntryDto> ledgerEntries
) {}
