package com.stockwatcher.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;

public record TradeExecutionRequest(
        @NotNull String action,
        @NotNull @Positive BigDecimal quantity,
        @NotNull @Positive BigDecimal price,
        BigDecimal feeAmount,
        BigDecimal slippageAmount,
        String sourceType,
        String sourceRef,
        String note,
        Instant executedAt
) {
}
