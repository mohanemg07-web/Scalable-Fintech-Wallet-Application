package com.wallet.controller;

import com.wallet.ai.TransactionSearchService;
import com.wallet.dto.NlpSearchResponse;
import com.wallet.dto.TransactionDetailDto;
import com.wallet.dto.TransactionDto;
import com.wallet.security.UserPrincipal;
import com.wallet.service.PdfExportService;
import com.wallet.service.TransactionService;
import com.wallet.service.TransferService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final TransactionSearchService searchService;
    private final TransferService transferService;
    private final PdfExportService pdfExportService;

    public TransactionController(TransactionService transactionService,
                                 TransactionSearchService searchService,
                                 TransferService transferService,
                                 PdfExportService pdfExportService) {
        this.transactionService = transactionService;
        this.searchService = searchService;
        this.transferService = transferService;
        this.pdfExportService = pdfExportService;
    }

    @GetMapping
    public ResponseEntity<Page<TransactionDto>> list(@AuthenticationPrincipal UserPrincipal principal,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(transactionService.listForUser(principal.getId(), page, size));
    }

    @GetMapping("/search")
    public ResponseEntity<NlpSearchResponse> search(@AuthenticationPrincipal UserPrincipal principal,
                                                    @RequestParam("q") String query,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(searchService.search(principal.getId(), query, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TransactionDetailDto> detail(@AuthenticationPrincipal UserPrincipal principal,
                                                       @PathVariable UUID id) {
        return ResponseEntity.ok(transactionService.detail(principal.getId(), id));
    }

    @PostMapping("/{id}/resend-receipt")
    public ResponseEntity<Map<String, String>> resendReceipt(@AuthenticationPrincipal UserPrincipal principal,
                                                             @PathVariable UUID id) {
        transferService.resendReceipt(id, principal.getId());
        return ResponseEntity.ok(Map.of("status", "queued"));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportPdf(@AuthenticationPrincipal UserPrincipal principal,
                                            @PathVariable UUID id) {
        byte[] pdf = pdfExportService.generateForUser(id, principal.getId());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=receipt-" + id + ".pdf")
                .body(pdf);
    }
}
