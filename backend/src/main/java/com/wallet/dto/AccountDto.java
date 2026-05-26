package com.wallet.dto;

import com.wallet.model.Account;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountDto(
        UUID id,
        UUID userId,
        String currency,
        BigDecimal balance
) {
    public static AccountDto from(Account a) {
        return new AccountDto(a.getId(), a.getUserId(), a.getCurrency(), a.getBalance());
    }
}
