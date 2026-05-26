package com.wallet.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Live currency conversion backed by https://open.er-api.com (no API key).
 * Rates are cached in Upstash Redis for 1 hour to keep latency low.
 */
@Service
public class CurrencyConversionService {

    private static final Logger log = LoggerFactory.getLogger(CurrencyConversionService.class);
    public static final List<String> SUPPORTED = List.of("USD", "EUR", "GBP", "INR", "JPY", "AUD", "CAD");
    private static final String CACHE_KEY = "exchange_rates";
    private static final long CACHE_TTL_SECONDS = 3600;

    /** Fallback rates used when the upstream provider is unreachable AND Redis is empty. */
    private static final Map<String, BigDecimal> FALLBACK_RATES = Map.of(
            "USD", new BigDecimal("1.0"),
            "EUR", new BigDecimal("0.92"),
            "GBP", new BigDecimal("0.79"),
            "INR", new BigDecimal("83.2"),
            "JPY", new BigDecimal("149.0"),
            "AUD", new BigDecimal("1.52"),
            "CAD", new BigDecimal("1.36")
    );

    private final RedisService redisService;
    private final WebClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public CurrencyConversionService(RedisService redisService) {
        this.redisService = redisService;
        this.client = WebClient.builder()
                .baseUrl("https://open.er-api.com")
                .build();
    }

    /** Returns USD-based rates: rate[X] = how many X you get for 1 USD. */
    public Map<String, BigDecimal> getRates() {
        return redisService.get(CACHE_KEY)
                .map(this::parseRates)
                .orElseGet(this::fetchAndCache);
    }

    public BigDecimal convert(BigDecimal amount, String from, String to) {
        if (from == null || from.isBlank()) from = "USD";
        if (to == null || to.isBlank()) to = "USD";
        if (from.equalsIgnoreCase(to)) return amount;
        if (!SUPPORTED.contains(from.toUpperCase()) || !SUPPORTED.contains(to.toUpperCase())) {
            throw new ApiException("UNSUPPORTED_CURRENCY",
                    "Unsupported currency. Supported: " + SUPPORTED, HttpStatus.BAD_REQUEST);
        }
        Map<String, BigDecimal> rates = getRates();
        BigDecimal fromRate = rates.getOrDefault(from.toUpperCase(), BigDecimal.ONE);
        BigDecimal toRate = rates.getOrDefault(to.toUpperCase(), BigDecimal.ONE);
        // amount (from) -> USD -> to
        BigDecimal inUsd = amount.divide(fromRate, 10, RoundingMode.HALF_UP);
        return inUsd.multiply(toRate).setScale(4, RoundingMode.HALF_UP);
    }

    /** Effective rate that turns 1 unit of {@code from} into {@code to}. */
    public BigDecimal rate(String from, String to) {
        BigDecimal one = BigDecimal.ONE;
        return convert(one, from, to);
    }

    private Map<String, BigDecimal> fetchAndCache() {
        try {
            JsonNode resp = client.get()
                    .uri("/v6/latest/USD")
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(3))
                    .block();
            if (resp == null || resp.get("rates") == null) {
                log.warn("Exchange rate provider returned no rates — using fallback");
                return FALLBACK_RATES;
            }
            JsonNode ratesNode = resp.get("rates");
            Map<String, BigDecimal> rates = new LinkedHashMap<>();
            for (String c : SUPPORTED) {
                JsonNode r = ratesNode.get(c);
                if (r != null) rates.put(c, new BigDecimal(r.asText()));
            }
            rates.put("USD", BigDecimal.ONE);
            try {
                redisService.setWithTtl(CACHE_KEY, mapper.writeValueAsString(rates), CACHE_TTL_SECONDS);
            } catch (Exception cacheErr) {
                log.warn("Could not cache exchange rates: {}", cacheErr.getMessage());
            }
            return rates;
        } catch (Exception e) {
            log.warn("Exchange rate fetch failed ({}), using fallback", e.getMessage());
            return FALLBACK_RATES;
        }
    }

    private Map<String, BigDecimal> parseRates(String json) {
        try {
            JsonNode node = mapper.readTree(json);
            Map<String, BigDecimal> rates = new LinkedHashMap<>();
            node.fieldNames().forEachRemaining(f -> rates.put(f, new BigDecimal(node.get(f).asText())));
            return rates;
        } catch (Exception e) {
            return FALLBACK_RATES;
        }
    }
}
