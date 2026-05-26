package com.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record TransferRequest(
        @Email @NotBlank String recipientEmail,
        @NotNull @DecimalMin(value = "0.0001", inclusive = true) BigDecimal amount,
        String currency,
        String description
) {}
