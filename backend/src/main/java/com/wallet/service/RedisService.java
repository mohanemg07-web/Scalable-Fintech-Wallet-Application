package com.wallet.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Thin wrapper around the Upstash Redis REST API.
 * All ops fail-open: if Redis is unreachable we return empty / 0 / false so the
 * business path can still run. Sliding-window counters MUST also have a TTL.
 */
@Service
public class RedisService {

    private static final Logger log = LoggerFactory.getLogger(RedisService.class);

    private final WebClient client;
    private final ObjectMapper mapper = new ObjectMapper();
    private final boolean enabled;

    public RedisService(@Value("${app.upstash.redis.url:}") String url,
                        @Value("${app.upstash.redis.token:}") String token) {
        this.enabled = url != null && !url.isBlank() && token != null && !token.isBlank();
        if (this.enabled) {
            this.client = WebClient.builder()
                    .baseUrl(url)
                    .defaultHeader("Authorization", "Bearer " + token)
                    .build();
        } else {
            this.client = null;
            log.warn("Upstash Redis not configured — RedisService running in no-op mode");
        }
    }

    public Optional<String> get(String key) {
        if (!enabled) return Optional.empty();
        try {
            JsonNode resp = client.get()
                    .uri("/get/{key}", key)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            if (resp == null || resp.get("result") == null || resp.get("result").isNull()) return Optional.empty();
            return Optional.of(resp.get("result").asText());
        } catch (Exception e) {
            log.warn("Redis GET failed for key {}: {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    public void setWithTtl(String key, String value, long ttlSeconds) {
        if (!enabled) return;
        try {
            client.post()
                    .uri(uri -> uri.path("/set/{key}/{value}")
                            .queryParam("EX", ttlSeconds)
                            .build(key, value))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
        } catch (Exception e) {
            log.warn("Redis SET failed for key {}: {}", key, e.getMessage());
        }
    }

    public void delete(String key) {
        if (!enabled) return;
        try {
            client.post()
                    .uri("/del/{key}", key)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
        } catch (Exception e) {
            log.warn("Redis DEL failed for key {}: {}", key, e.getMessage());
        }
    }

    /**
     * Increment a counter and (re)apply TTL. Returns the new value, or 0 on failure.
     */
    public long incrementWithTtl(String key, long ttlSeconds) {
        if (!enabled) return 0;
        try {
            JsonNode incrResp = client.post()
                    .uri("/incr/{key}", key)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            long value = incrResp != null && incrResp.get("result") != null ? incrResp.get("result").asLong() : 0;
            client.post()
                    .uri("/expire/{key}/{ttl}", key, String.valueOf(ttlSeconds))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            return value;
        } catch (Exception e) {
            log.warn("Redis INCR failed for key {}: {}", key, e.getMessage());
            return 0;
        }
    }

    /**
     * Sliding-window using a ZSET: removes entries older than `windowSeconds`,
     * adds the new entry, applies TTL, returns the resulting cardinality.
     */
    public long slidingWindowAdd(String key, long nowMillis, long windowSeconds) {
        if (!enabled) return 0;
        try {
            long cutoff = nowMillis - (windowSeconds * 1000L);
            String member = nowMillis + ":" + Math.random();
            client.post()
                    .uri(uri -> uri.path("/zremrangebyscore/{key}/{min}/{max}")
                            .build(key, "0", String.valueOf(cutoff)))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            client.post()
                    .uri("/zadd/{key}/{score}/{member}", key, String.valueOf(nowMillis), member)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            client.post()
                    .uri("/expire/{key}/{ttl}", key, String.valueOf(windowSeconds + 5))
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            JsonNode countResp = client.get()
                    .uri("/zcard/{key}", key)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            return countResp != null && countResp.get("result") != null ? countResp.get("result").asLong() : 0;
        } catch (Exception e) {
            log.warn("Redis sliding window failed for key {}: {}", key, e.getMessage());
            return 0;
        }
    }

    public void blacklistRefresh(String token, long ttlSeconds) {
        setWithTtl("refresh:bl:" + hash(token), "1", ttlSeconds);
    }

    public boolean isRefreshBlacklisted(String token) {
        return get("refresh:bl:" + hash(token)).isPresent();
    }

    private String hash(String value) {
        return Integer.toHexString(value.hashCode());
    }

    public boolean isEnabled() {
        return enabled;
    }
}
