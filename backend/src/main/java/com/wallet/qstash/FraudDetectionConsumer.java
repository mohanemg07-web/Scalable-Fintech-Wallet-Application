package com.wallet.qstash;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.wallet.ai.FraudExplainerService;
import com.wallet.model.Transaction;
import com.wallet.model.TransactionStatus;
import com.wallet.repository.TransactionRepository;
import com.wallet.service.RedisService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Optional;

/**
 * QStash webhook endpoint for transaction events.
 *
 * QStash POSTs the JSON payload published by {@link TransactionEventProducer} to this
 * controller. We verify the {@code Upstash-Signature} JWT header (when a signing key is
 * configured), then run the same three rule-based fraud checks that the previous Kafka
 * consumer ran, against Upstash Redis sliding-window counters. Target latency under 50 ms.
 *
 * Rules:
 *   1. Amount > 10x sender's 30-day completed-transaction average.
 *   2. > 5 sends from same sender in 60 seconds.
 *   3. > 3 receives by same receiver in 600 seconds.
 *
 * The {@link #handle(TransactionEvent)} method is also called directly by
 * {@link TransactionEventProducer} when QStash credentials are not configured (local dev).
 */
@RestController
@RequestMapping("/internal")
public class FraudDetectionConsumer {

    private static final Logger log = LoggerFactory.getLogger(FraudDetectionConsumer.class);

    private final TransactionRepository transactionRepository;
    private final RedisService redisService;
    private final FraudExplainerService fraudExplainerService;
    private final ObjectMapper mapper;
    private final String currentSigningKey;
    private final String nextSigningKey;

    public FraudDetectionConsumer(TransactionRepository transactionRepository,
                                  RedisService redisService,
                                  FraudExplainerService fraudExplainerService,
                                  @Value("${app.upstash.qstash.current-signing-key:}") String currentSigningKey,
                                  @Value("${app.upstash.qstash.next-signing-key:}") String nextSigningKey) {
        this.transactionRepository = transactionRepository;
        this.redisService = redisService;
        this.fraudExplainerService = fraudExplainerService;
        this.currentSigningKey = currentSigningKey;
        this.nextSigningKey = nextSigningKey;
        this.mapper = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @PostMapping("/fraud-webhook")
    public ResponseEntity<String> webhook(@RequestBody(required = false) String rawBody,
                                          @RequestHeader(value = "Upstash-Signature", required = false) String signature) {
        if (rawBody == null) {
            return ResponseEntity.badRequest().body("empty body");
        }
        if (!verifySignature(signature, rawBody)) {
            log.warn("Rejecting QStash webhook — invalid signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("invalid signature");
        }
        try {
            TransactionEvent event = mapper.readValue(rawBody, TransactionEvent.class);
            handle(event);
            return ResponseEntity.ok("processed");
        } catch (Exception e) {
            log.error("Failed to process fraud webhook payload: {}", rawBody, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("error");
        }
    }

    @Transactional
    public void handle(TransactionEvent event) {
        long start = System.currentTimeMillis();
        try {
            FraudVerdict verdict = evaluate(event);
            if (verdict.flagged()) {
                Optional<Transaction> opt = transactionRepository.findById(event.transactionId());
                if (opt.isPresent()) {
                    Transaction tx = opt.get();
                    tx.setStatus(TransactionStatus.FLAGGED);
                    tx.setFraudScore(verdict.score());
                    String technicalReason = verdict.reason();
                    String humanExplanation = fraudExplainerService.explain(
                            tx.getAmount(), verdict.score(), technicalReason, verdict.context());
                    tx.setFraudReason(humanExplanation != null ? humanExplanation : technicalReason);
                    transactionRepository.save(tx);
                    log.info("Flagged tx {} score {} latency {}ms", tx.getId(), verdict.score(),
                            System.currentTimeMillis() - start);
                }
            }
        } catch (Exception e) {
            log.error("Fraud evaluation failed for tx {}", event.transactionId(), e);
        }
    }

    private FraudVerdict evaluate(TransactionEvent event) {
        BigDecimal amount = event.amount();
        long now = System.currentTimeMillis();

        long senderVelocity = redisService.slidingWindowAdd(
                "fraud:sender:" + event.senderId(), now, 60);
        long receiverVelocity = redisService.slidingWindowAdd(
                "fraud:receiver:" + event.receiverId(), now, 600);

        OffsetDateTime since = OffsetDateTime.now().minusDays(30);
        BigDecimal avg;
        try {
            avg = Optional.ofNullable(transactionRepository.averageAmountForSenderSince(event.senderId(), since))
                    .orElse(BigDecimal.ZERO);
        } catch (Exception e) {
            avg = BigDecimal.ZERO;
        }

        boolean amountSpike = avg.signum() > 0 &&
                amount.compareTo(avg.multiply(BigDecimal.TEN)) > 0;
        boolean senderBurst = senderVelocity > 5;
        boolean receiverBurst = receiverVelocity > 3;

        double score = 0.0;
        StringBuilder reason = new StringBuilder();
        if (amountSpike) {
            score += 0.5;
            reason.append("AMOUNT_SPIKE(amount=").append(amount)
                    .append(",avg30d=").append(avg.setScale(2, RoundingMode.HALF_UP)).append("); ");
        }
        if (senderBurst) {
            score += 0.3;
            reason.append("SENDER_BURST(").append(senderVelocity).append("/60s); ");
        }
        if (receiverBurst) {
            score += 0.25;
            reason.append("RECEIVER_BURST(").append(receiverVelocity).append("/600s); ");
        }
        score = Math.min(score, 1.0);

        boolean flagged = amountSpike || senderBurst || receiverBurst;
        String context = String.format("senderVelocity60s=%d receiverVelocity10m=%d avg30d=%s",
                senderVelocity, receiverVelocity, avg.toPlainString());
        return new FraudVerdict(flagged, score, reason.toString().trim(), context);
    }

    /**
     * Verifies the {@code Upstash-Signature} JWT. Returns {@code true} if the header
     * authenticates against either signing key, or if no signing key is configured
     * (fail-open for local dev — production deployments MUST configure the key).
     */
    private boolean verifySignature(String header, String body) {
        boolean haveCurrent = currentSigningKey != null && !currentSigningKey.isBlank();
        boolean haveNext = nextSigningKey != null && !nextSigningKey.isBlank();
        if (!haveCurrent && !haveNext) {
            log.warn("QStash signing key not configured — accepting webhook without verification");
            return true;
        }
        if (header == null || header.isBlank()) return false;
        return verifyWith(header, body, currentSigningKey) || verifyWith(header, body, nextSigningKey);
    }

    private boolean verifyWith(String jwt, String body, String key) {
        if (key == null || key.isBlank()) return false;
        try {
            SecretKeySpec secret = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            Claims claims = Jwts.parser().verifyWith(secret).build().parseSignedClaims(jwt).getPayload();
            if (!"Upstash".equals(claims.getIssuer())) return false;
            String bodyClaim = claims.get("body", String.class);
            if (bodyClaim == null) return false;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String computed = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(md.digest(body.getBytes(StandardCharsets.UTF_8)));
            return computed.equals(bodyClaim);
        } catch (Exception e) {
            log.debug("Signature verification with key failed: {}", e.getMessage());
            return false;
        }
    }

    public record FraudVerdict(boolean flagged, double score, String reason, String context) {}
}
