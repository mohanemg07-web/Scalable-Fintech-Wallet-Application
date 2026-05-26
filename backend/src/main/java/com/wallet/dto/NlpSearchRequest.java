package com.wallet.dto;

import jakarta.validation.constraints.NotBlank;

public record NlpSearchRequest(
        @NotBlank String query,
        Integer page,
        Integer size
) {}
