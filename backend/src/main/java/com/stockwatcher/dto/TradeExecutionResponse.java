package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TradeExecutionResponse(
        Long id,
        Long targetId,
        String symbol,
        String action,
        BigDecimal quantity,
        BigDecimal price,
        BigDecimal feeAmount,
        BigDecimal slippageAmount,
        BigDecimal grossAmount,
        BigDecimal netAmount,
        BigDecimal realizedProfitAmount,
        Double realizedProfitPercent,
        String sourceType,
        String sourceRef,
        String note,
        Instant executedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
