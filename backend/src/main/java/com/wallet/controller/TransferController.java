package com.wallet.controller;

import com.wallet.dto.TransactionDto;
import com.wallet.dto.TransferRequest;
import com.wallet.model.Transaction;
import com.wallet.security.UserPrincipal;
import com.wallet.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<TransactionDto> create(@AuthenticationPrincipal UserPrincipal principal,
                                                 @Valid @RequestBody TransferRequest req) {
        Transaction tx = transferService.transferByEmail(principal.getId(), req.recipientEmail(),
                req.amount(), req.currency(), req.description());
        return ResponseEntity.ok(TransactionDto.from(tx));
    }
}
