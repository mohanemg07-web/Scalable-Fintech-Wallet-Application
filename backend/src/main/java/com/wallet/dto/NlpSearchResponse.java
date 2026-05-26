package com.wallet.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record NlpSearchResponse(
        ParsedFilters parsedFilters,
        Page<TransactionDto> results,
        boolean aiFallback
) {
    public record ParsedFilters(
            String descriptionContains,
            Double minAmount,
            Double maxAmount,
            Integer daysBack,
            String status,
            List<String> chips
    ) {}
}
