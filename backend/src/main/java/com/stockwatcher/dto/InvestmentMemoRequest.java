package com.stockwatcher.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;

public record InvestmentMemoRequest(
        @NotBlank String title,
        String body,
        String status,
        Instant dueAt,
        String sourceUrl,
        String linkedThemeName,
        String decisionAction,
        BigDecimal plannedPrice,
        BigDecimal plannedQuantity
) {
}
