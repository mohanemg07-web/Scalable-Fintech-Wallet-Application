package com.wallet.service;

import com.wallet.model.Account;
import com.wallet.model.LedgerDirection;
import com.wallet.model.LedgerEntry;
import com.wallet.model.User;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.LedgerEntryRepository;
import com.wallet.repository.TransactionRepository;
import com.wallet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Concurrency contract test. Verifies that 10 parallel transfers between two accounts:
 *   - Never let the ledger drift (sum of DEBITs == sum of CREDITs == total moved).
 *   - Never let the sender balance go negative (starts at 1000, each transfer is 10).
 *   - Produce exactly 2 ledger rows per successful transfer.
 *
 * Postgres provisioning:
 *   - If TEST_DB_JDBC_URL is set, the test uses that database directly (lets you reuse a
 *     locally-running Postgres when Testcontainers cannot reach the Docker daemon).
 *   - Otherwise it falls back to a Testcontainers PostgreSQLContainer.
 */
@SpringBootTest
class TransferServiceIntegrationTest {

    private static PostgreSQLContainer<?> POSTGRES;

    static {
        if (System.getenv("TEST_DB_JDBC_URL") == null) {
            POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("wallet_test")
                    .withUsername("test")
                    .withPassword("test");
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        String externalUrl = System.getenv("TEST_DB_JDBC_URL");
        if (externalUrl != null) {
            r.add("spring.datasource.url", () -> externalUrl);
            r.add("spring.datasource.username", () -> envOrDefault("TEST_DB_USERNAME", "test"));
            r.add("spring.datasource.password", () -> envOrDefault("TEST_DB_PASSWORD", "test"));
        } else {
            r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            r.add("spring.datasource.username", POSTGRES::getUsername);
            r.add("spring.datasource.password", POSTGRES::getPassword);
        }
        r.add("app.jwt.secret", () -> "test-secret-test-secret-test-secret-1234");
        r.add("spring.security.oauth2.client.registration.google.client-id", () -> "test-client-id");
        r.add("spring.security.oauth2.client.registration.google.client-secret", () -> "test-client-secret");
        r.add("app.upstash.redis.url", () -> "");
        r.add("app.upstash.redis.token", () -> "");
        r.add("app.upstash.qstash.token", () -> "");
        r.add("app.upstash.qstash.destination-url", () -> "");
        r.add("app.upstash.qstash.current-signing-key", () -> "");
        r.add("app.upstash.qstash.next-signing-key", () -> "");
        r.add("app.openai.api-key", () -> "");
    }

    private static String envOrDefault(String name, String def) {
        String v = System.getenv(name);
        return v != null ? v : def;
    }

    @Autowired TransferService transferService;
    @Autowired UserRepository userRepository;
    @Autowired AccountRepository accountRepository;
    @Autowired TransactionRepository transactionRepository;
    @Autowired LedgerEntryRepository ledgerEntryRepository;

    private UUID senderAccountId;
    private UUID receiverAccountId;

    @BeforeEach
    void seed() {
        transactionRepository.deleteAll();
        ledgerEntryRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();

        User sender = userRepository.save(User.builder()
                .email("alice@test.com").name("Alice").role("USER").passwordHash("x").build());
        User receiver = userRepository.save(User.builder()
                .email("bob@test.com").name("Bob").role("USER").passwordHash("x").build());

        Account senderAcct = accountRepository.save(Account.builder()
                .userId(sender.getId()).currency("USD").balance(new BigDecimal("1000.0000")).build());
        Account receiverAcct = accountRepository.save(Account.builder()
                .userId(receiver.getId()).currency("USD").balance(new BigDecimal("0.0000")).build());

        this.senderAccountId = senderAcct.getId();
        this.receiverAccountId = receiverAcct.getId();
    }

    @Test
    void concurrentTransfersPreserveLedgerInvariant() throws Exception {
        int threads = 10;
        BigDecimal each = new BigDecimal("10.0000");
        ExecutorService exec = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new java.util.ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(exec.submit(() -> {
                try {
                    start.await();
                    transferService.transfer(senderAccountId, receiverAccountId, each,
                            "concurrent-" + Thread.currentThread().getId());
                    successes.incrementAndGet();
                } catch (Exception e) {
                    conflicts.incrementAndGet();
                }
            }));
        }
        start.countDown();
        for (Future<?> f : futures) f.get(60, TimeUnit.SECONDS);
        exec.shutdown();

        Account sender = accountRepository.findById(senderAccountId).orElseThrow();
        Account receiver = accountRepository.findById(receiverAccountId).orElseThrow();

        BigDecimal expectedMoved = each.multiply(BigDecimal.valueOf(successes.get()));
        assertEquals(new BigDecimal("1000.0000").subtract(expectedMoved).stripTrailingZeros(),
                sender.getBalance().stripTrailingZeros(),
                "Sender balance must reflect every successful transfer exactly");
        assertEquals(expectedMoved.stripTrailingZeros(), receiver.getBalance().stripTrailingZeros(),
                "Receiver balance must equal total moved");
        assertTrue(sender.getBalance().signum() >= 0, "Sender balance must never go negative");

        List<LedgerEntry> entries = ledgerEntryRepository.findAll();
        BigDecimal debitSum = entries.stream()
                .filter(e -> e.getDirection() == LedgerDirection.DEBIT)
                .map(LedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal creditSum = entries.stream()
                .filter(e -> e.getDirection() == LedgerDirection.CREDIT)
                .map(LedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(debitSum.stripTrailingZeros(), creditSum.stripTrailingZeros(),
                "Double-entry ledger must always balance");
        assertEquals(2 * successes.get(), entries.size(),
                "Each successful transfer must produce exactly two ledger rows");
        assertEquals(threads, successes.get() + conflicts.get(),
                "Every submitted transfer must terminate in success or controlled conflict");
    }
}
