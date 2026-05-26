package com.wallet.controller;

import com.wallet.service.CurrencyConversionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/exchange-rates")
public class ExchangeRateController {

    private final CurrencyConversionService currencyService;

    public ExchangeRateController(CurrencyConversionService currencyService) {
        this.currencyService = currencyService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> rates() {
        Map<String, BigDecimal> rates = currencyService.getRates();
        return ResponseEntity.ok(Map.of(
                "base", "USD",
                "supported", CurrencyConversionService.SUPPORTED,
                "rates", rates
        ));
    }
}
