package com.wallet.service;

import com.wallet.dto.LedgerEntryDto;
import com.wallet.dto.TransactionDetailDto;
import com.wallet.dto.TransactionDto;
import com.wallet.exception.ApiException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.model.TransactionStatus;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.LedgerEntryRepository;
import com.wallet.repository.TransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final AccountRepository accountRepository;

    public TransactionService(TransactionRepository transactionRepository,
                              LedgerEntryRepository ledgerEntryRepository,
                              AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.accountRepository = accountRepository;
    }

    public Page<TransactionDto> listForUser(UUID userId, int page, int size) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
        return transactionRepository.findByAccount(
                account.getId(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        ).map(TransactionDto::from);
    }

    public TransactionDetailDto detail(UUID userId, UUID transactionId) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException("TRANSACTION_NOT_FOUND", "Transaction not found", HttpStatus.NOT_FOUND));
        boolean owns = account.getId().equals(tx.getSenderId()) || account.getId().equals(tx.getReceiverId());
        if (!owns) {
            throw new ApiException("FORBIDDEN", "Cannot view this transaction", HttpStatus.FORBIDDEN);
        }
        List<LedgerEntryDto> entries = ledgerEntryRepository.findByTransactionId(transactionId)
                .stream().map(LedgerEntryDto::from).toList();
        return new TransactionDetailDto(TransactionDto.from(tx), entries);
    }

    public Page<TransactionDto> listFlagged(int page, int size) {
        return transactionRepository.findByStatus(
                TransactionStatus.FLAGGED,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        ).map(TransactionDto::from);
    }

    @Transactional
    public TransactionDto markReviewed(UUID transactionId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException("TRANSACTION_NOT_FOUND", "Transaction not found", HttpStatus.NOT_FOUND));
        tx.setReviewed(true);
        Transaction saved = transactionRepository.save(tx);
        return TransactionDto.from(saved);
    }
}
