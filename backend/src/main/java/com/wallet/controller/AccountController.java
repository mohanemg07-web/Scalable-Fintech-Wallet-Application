package com.wallet.controller;

import com.wallet.dto.AccountDto;
import com.wallet.security.UserPrincipal;
import com.wallet.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/me")
    public ResponseEntity<AccountDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(AccountDto.from(accountService.getByUserId(principal.getId())));
    }

    @GetMapping("/me/balance")
    public ResponseEntity<Map<String, BigDecimal>> balance(@AuthenticationPrincipal UserPrincipal principal) {
        BigDecimal balance = accountService.getBalanceCached(principal.getId());
        return ResponseEntity.ok(Map.of("balance", balance));
    }
}
