package com.wallet.controller;

import com.wallet.ai.FraudExplainerService;
import com.wallet.dto.TransactionDto;
import com.wallet.service.TransactionService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final TransactionService transactionService;
    private final FraudExplainerService fraudExplainerService;

    public AdminController(TransactionService transactionService,
                           FraudExplainerService fraudExplainerService) {
        this.transactionService = transactionService;
        this.fraudExplainerService = fraudExplainerService;
    }

    @GetMapping("/flagged")
    public ResponseEntity<Page<TransactionDto>> flagged(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(transactionService.listFlagged(page, size));
    }

    @PostMapping("/transactions/{id}/review")
    public ResponseEntity<TransactionDto> review(@PathVariable UUID id) {
        TransactionDto dto = transactionService.markReviewed(id);
        fraudExplainerService.recordReviewed();
        return ResponseEntity.ok(dto);
    }

    @GetMapping("/metrics/fraud-response-rate")
    public ResponseEntity<Map<String, Double>> responseRate() {
        return ResponseEntity.ok(Map.of("responseRate", fraudExplainerService.getResponseRate()));
    }
}
