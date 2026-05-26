package com.wallet.service;

import com.wallet.exception.ApiException;
import com.wallet.model.Account;
import com.wallet.repository.AccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final RedisService redisService;

    public AccountService(AccountRepository accountRepository, RedisService redisService) {
        this.accountRepository = accountRepository;
        this.redisService = redisService;
    }

    public Account getByUserId(UUID userId) {
        return accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
    }

    public BigDecimal getBalanceCached(UUID userId) {
        Account account = getByUserId(userId);
        String key = "balance:" + account.getId();
        return redisService.get(key)
                .map(BigDecimal::new)
                .orElseGet(() -> {
                    BigDecimal balance = account.getBalance();
                    redisService.setWithTtl(key, balance.toPlainString(), 5);
                    return balance;
                });
    }
}
