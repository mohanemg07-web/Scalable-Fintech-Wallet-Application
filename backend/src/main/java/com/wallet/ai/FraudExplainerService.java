package com.wallet.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class FraudExplainerService {

    private static final Logger log = LoggerFactory.getLogger(FraudExplainerService.class);
    private static final String SYSTEM_PROMPT =
            "You are a fraud analyst assistant. Explain fraud alerts in 1-2 plain English sentences " +
            "that a non-technical user would understand. Be factual, concise, and not alarmist.";

    private final OpenAiClient openAi;

    private final AtomicLong flaggedTotal = new AtomicLong();
    private final AtomicLong reviewedTotal = new AtomicLong();

    public FraudExplainerService(OpenAiClient openAi) {
        this.openAi = openAi;
    }

    /**
     * Returns a plain-English explanation. On any failure or timeout, returns the raw reason
     * so the row still has a usable value.
     */
    public String explain(BigDecimal amount, double fraudScore, String rawReason, String velocityContext) {
        flaggedTotal.incrementAndGet();
        try {
            String userMsg = String.format(
                    "Transaction amount: $%s%nFraud score: %.2f%nDetected signals: %s%nVelocity context: %s%n%n" +
                    "Write a 1-2 sentence explanation for the account holder.",
                    amount.toPlainString(), fraudScore, rawReason, velocityContext);
            String text = openAi.chat(SYSTEM_PROMPT, userMsg, false);
            return text == null || text.isBlank() ? rawReason : text.trim();
        } catch (Exception e) {
            log.warn("FraudExplainer failed: {}", e.getMessage());
            return rawReason;
        }
    }

    public void recordReviewed() {
        reviewedTotal.incrementAndGet();
    }

    public double getResponseRate() {
        long flagged = flaggedTotal.get();
        if (flagged == 0) return 0.0;
        return (double) reviewedTotal.get() / (double) flagged;
    }
}
