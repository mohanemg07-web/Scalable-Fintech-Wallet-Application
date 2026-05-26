package com.wallet.service;

import com.wallet.exception.ApiException;
import com.wallet.qstash.TransactionEventProducer;
import com.wallet.model.*;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.LedgerEntryRepository;
import com.wallet.repository.TransactionRepository;
import com.wallet.repository.UserRepository;
import jakarta.persistence.OptimisticLockException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);
    private static final int MAX_RETRIES = 3;

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final UserRepository userRepository;
    private final TransactionEventProducer eventProducer;
    private final RedisService redisService;
    private final EmailService emailService;
    private final CurrencyConversionService currencyService;
    private final TransactionTemplate txTemplate;

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           LedgerEntryRepository ledgerEntryRepository,
                           UserRepository userRepository,
                           TransactionEventProducer eventProducer,
                           RedisService redisService,
                           EmailService emailService,
                           CurrencyConversionService currencyService,
                           PlatformTransactionManager txManager) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.userRepository = userRepository;
        this.eventProducer = eventProducer;
        this.redisService = redisService;
        this.emailService = emailService;
        this.currencyService = currencyService;
        this.txTemplate = new TransactionTemplate(txManager);
        // Each retry must run in its own fresh transaction.
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Transaction transferByEmail(UUID senderUserId, String recipientEmail, BigDecimal amount,
                                       String requestedCurrency, String description) {
        User sender = userRepository.findById(senderUserId)
                .orElseThrow(() -> new ApiException("USER_NOT_FOUND", "Sender not found", HttpStatus.NOT_FOUND));
        if (sender.getEmail().equalsIgnoreCase(recipientEmail)) {
            throw new ApiException("SELF_TRANSFER", "Cannot transfer to yourself", HttpStatus.BAD_REQUEST);
        }
        User receiver = userRepository.findByEmail(recipientEmail)
                .orElseThrow(() -> new ApiException("RECIPIENT_NOT_FOUND", "No user with that email", HttpStatus.NOT_FOUND));
        Account senderAccount = accountRepository.findByUserId(sender.getId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Sender account missing", HttpStatus.NOT_FOUND));
        Account receiverAccount = accountRepository.findByUserId(receiver.getId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Receiver account missing", HttpStatus.NOT_FOUND));
        return transfer(senderAccount.getId(), receiverAccount.getId(), amount, requestedCurrency, description);
    }

    /** Backwards-compatible overload — currency defaults to the sender account's currency. */
    public Transaction transfer(UUID senderAccountId, UUID receiverAccountId, BigDecimal amount, String description) {
        return transfer(senderAccountId, receiverAccountId, amount, null, description);
    }

    /**
     * Performs a P2P transfer with pessimistic ID-ordered locking + optimistic-version retry.
     * Both ledger entries and the transaction row are written in the same DB transaction.
     * QStash publish is registered as an after-commit synchronization so it never blocks the
     * HTTP thread on the DB transaction commit.
     *
     * The retry loop runs OUTSIDE the transaction — each attempt starts its own fresh
     * transaction via {@link TransactionTemplate} so an {@link OptimisticLockException} on
     * one attempt cleanly rolls back and lets the next attempt observe fresh row versions.
     */
    public Transaction transfer(UUID senderAccountId, UUID receiverAccountId, BigDecimal amount,
                                String requestedCurrency, String description) {
        if (amount == null || amount.signum() <= 0) {
            throw new ApiException("INVALID_AMOUNT", "Amount must be positive", HttpStatus.BAD_REQUEST);
        }
        if (senderAccountId.equals(receiverAccountId)) {
            throw new ApiException("SELF_TRANSFER", "Sender and receiver are identical", HttpStatus.BAD_REQUEST);
        }

        int attempt = 0;
        while (true) {
            try {
                return txTemplate.execute(status ->
                        doTransfer(senderAccountId, receiverAccountId, amount, requestedCurrency, description));
            } catch (OptimisticLockingFailureException | OptimisticLockException e) {
                attempt++;
                if (attempt >= MAX_RETRIES) {
                    log.warn("Transfer failed after {} retries due to optimistic lock conflict", MAX_RETRIES);
                    throw new ApiException("CONCURRENT_MODIFICATION",
                            "Could not complete transfer due to concurrent activity. Please retry.",
                            HttpStatus.CONFLICT);
                }
                log.info("Optimistic lock collision on attempt {} — retrying", attempt);
            }
        }
    }

    private Transaction doTransfer(UUID senderAccountId, UUID receiverAccountId, BigDecimal requestedAmount,
                                   String requestedCurrency, String description) {
        List<UUID> orderedIds = List.of(senderAccountId, receiverAccountId).stream()
                .sorted(Comparator.naturalOrder())
                .toList();

        List<Account> locked = accountRepository.lockAccountsForUpdate(orderedIds);
        if (locked.size() != 2) {
            throw new ApiException("ACCOUNT_NOT_FOUND", "Could not lock both accounts", HttpStatus.NOT_FOUND);
        }
        Account senderAccount = locked.stream().filter(a -> a.getId().equals(senderAccountId)).findFirst().orElseThrow();
        Account receiverAccount = locked.stream().filter(a -> a.getId().equals(receiverAccountId)).findFirst().orElseThrow();

        // Convert requested amount into the sender account's currency (where the debit happens).
        String originalCurrency = requestedCurrency != null && !requestedCurrency.isBlank()
                ? requestedCurrency.toUpperCase()
                : senderAccount.getCurrency();
        BigDecimal amount;
        BigDecimal exchangeRate;
        if (originalCurrency.equalsIgnoreCase(senderAccount.getCurrency())) {
            amount = requestedAmount;
            exchangeRate = BigDecimal.ONE;
        } else {
            amount = currencyService.convert(requestedAmount, originalCurrency, senderAccount.getCurrency());
            exchangeRate = currencyService.rate(originalCurrency, senderAccount.getCurrency());
        }

        if (!senderAccount.getCurrency().equals(receiverAccount.getCurrency())) {
            throw new ApiException("CURRENCY_MISMATCH", "Accounts must share currency", HttpStatus.BAD_REQUEST);
        }
        if (senderAccount.getBalance().compareTo(amount) < 0) {
            throw new ApiException("INSUFFICIENT_FUNDS", "Insufficient balance", HttpStatus.BAD_REQUEST);
        }

        BigDecimal newSenderBalance = senderAccount.getBalance().subtract(amount);
        BigDecimal newReceiverBalance = receiverAccount.getBalance().add(amount);
        senderAccount.setBalance(newSenderBalance);
        receiverAccount.setBalance(newReceiverBalance);
        accountRepository.save(senderAccount);
        accountRepository.save(receiverAccount);

        Transaction tx = Transaction.builder()
                .senderId(senderAccount.getId())
                .receiverId(receiverAccount.getId())
                .amount(amount)
                .currency(senderAccount.getCurrency())
                .description(description)
                .status(TransactionStatus.COMPLETED)
                .reviewed(false)
                .originalAmount(requestedAmount)
                .originalCurrency(originalCurrency)
                .convertedAmount(amount)
                .convertedCurrency(senderAccount.getCurrency())
                .exchangeRate(exchangeRate)
                .build();
        tx = transactionRepository.save(tx);

        LedgerEntry debit = LedgerEntry.builder()
                .transactionId(tx.getId())
                .accountId(senderAccount.getId())
                .direction(LedgerDirection.DEBIT)
                .amount(amount)
                .balanceAfter(newSenderBalance)
                .build();
        LedgerEntry credit = LedgerEntry.builder()
                .transactionId(tx.getId())
                .accountId(receiverAccount.getId())
                .direction(LedgerDirection.CREDIT)
                .amount(amount)
                .balanceAfter(newReceiverBalance)
                .build();
        ledgerEntryRepository.save(debit);
        ledgerEntryRepository.save(credit);

        invalidateBalanceCache(senderAccount.getId());
        invalidateBalanceCache(receiverAccount.getId());

        final UUID txId = tx.getId();
        final UUID sId = senderAccount.getId();
        final UUID rId = receiverAccount.getId();
        final BigDecimal txAmount = amount;

        final UUID senderUserId = senderAccount.getUserId();
        final UUID receiverUserId = receiverAccount.getUserId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventProducer.publishAsync(txId, sId, rId, txAmount);
                    notifyByEmail(senderUserId, receiverUserId, txAmount, txId);
                }
            });
        } else {
            eventProducer.publishAsync(txId, sId, rId, txAmount);
            notifyByEmail(senderUserId, receiverUserId, txAmount, txId);
        }
        return tx;
    }

    private void invalidateBalanceCache(UUID accountId) {
        redisService.delete("balance:" + accountId);
        redisService.delete("tx:list:" + accountId);
    }

    private void notifyByEmail(UUID senderUserId, UUID receiverUserId, BigDecimal amount, UUID txId) {
        try {
            User sender = userRepository.findById(senderUserId).orElse(null);
            User receiver = userRepository.findById(receiverUserId).orElse(null);
            if (sender != null && receiver != null) {
                emailService.sendTransferSentEmail(sender.getEmail(), receiver.getName(), amount, txId.toString());
                emailService.sendTransferReceivedEmail(receiver.getEmail(), sender.getName(), amount, txId.toString());
            }
        } catch (Exception e) {
            log.warn("Email notification failed for tx {}: {}", txId, e.getMessage());
        }
    }

    /**
     * Re-sends both transfer receipt emails for an existing completed transaction.
     * Used by the "Email receipt" button on the transaction detail page.
     */
    public void resendReceipt(UUID transactionId, UUID requestingUserId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException("TRANSACTION_NOT_FOUND", "Transaction not found", HttpStatus.NOT_FOUND));
        Account senderAccount = accountRepository.findById(tx.getSenderId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Sender account missing", HttpStatus.NOT_FOUND));
        Account receiverAccount = accountRepository.findById(tx.getReceiverId())
                .orElseThrow(() -> new ApiException("ACCOUNT_NOT_FOUND", "Receiver account missing", HttpStatus.NOT_FOUND));
        if (!senderAccount.getUserId().equals(requestingUserId) && !receiverAccount.getUserId().equals(requestingUserId)) {
            throw new ApiException("FORBIDDEN", "Cannot resend receipt for this transaction", HttpStatus.FORBIDDEN);
        }
        notifyByEmail(senderAccount.getUserId(), receiverAccount.getUserId(), tx.getAmount(), tx.getId());
    }
}
