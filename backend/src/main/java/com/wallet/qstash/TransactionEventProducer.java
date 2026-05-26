package com.wallet.qstash;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Publishes transaction events to Upstash QStash via its REST API.
 * Must never block the HTTP request thread that triggered the transfer.
 *
 * QStash REST contract (https://upstash.com/docs/qstash):
 *   POST https://qstash.upstash.io/v2/publish/{destination}
 *   Authorization: Bearer ${UPSTASH_QSTASH_TOKEN}
 *   Content-Type: application/json
 *   Body: arbitrary JSON, delivered verbatim to the destination URL.
 *
 * Destination is a URL-encoded full URL (so QStash knows where to POST), or a
 * URL-group / topic name configured in the QStash console.
 */
@Component
public class TransactionEventProducer {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventProducer.class);
    private static final String QSTASH_BASE = "https://qstash.upstash.io";

    private final WebClient client;
    private final String destination;
    private final boolean enabled;
    private final ObjectMapper mapper;
    private final FraudDetectionConsumer localConsumer;

    public TransactionEventProducer(@Value("${app.upstash.qstash.token:}") String token,
                                    @Value("${app.upstash.qstash.destination-url:}") String destination,
                                    @Lazy FraudDetectionConsumer localConsumer) {
        this.destination = destination;
        this.localConsumer = localConsumer;
        this.mapper = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.enabled = token != null && !token.isBlank() && destination != null && !destination.isBlank();
        if (this.enabled) {
            this.client = WebClient.builder()
                    .baseUrl(QSTASH_BASE)
                    .defaultHeader("Authorization", "Bearer " + token)
                    .defaultHeader("Content-Type", "application/json")
                    .build();
        } else {
            this.client = null;
            log.warn("Upstash QStash not configured — events will be dispatched in-process to fraud consumer");
        }
    }

    @Async
    public CompletableFuture<Void> publishAsync(UUID transactionId, UUID senderId, UUID receiverId, BigDecimal amount) {
        TransactionEvent event = new TransactionEvent(transactionId, senderId, receiverId, amount, Instant.now());
        if (!enabled) {
            try {
                localConsumer.handle(event);
            } catch (Exception e) {
                log.error("Local fraud consumer dispatch failed", e);
            }
            return CompletableFuture.completedFuture(null);
        }
        try {
            String payload = mapper.writeValueAsString(event);
            String encodedDestination = isUrl(destination)
                    ? URLEncoder.encode(destination, StandardCharsets.UTF_8)
                    : destination;
            client.post()
                    .uri("/v2/publish/{dest}", encodedDestination)
                    .bodyValue(payload)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(3))
                    .doOnError(err -> log.warn("QStash publish failed: {}", err.getMessage()))
                    .onErrorResume(err -> reactor.core.publisher.Mono.empty())
                    .subscribe();
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize event", e);
        }
        return CompletableFuture.completedFuture(null);
    }

    private boolean isUrl(String s) {
        return s.startsWith("http://") || s.startsWith("https://");
    }
}
