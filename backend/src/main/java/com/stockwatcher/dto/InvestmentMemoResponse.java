package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InvestmentMemoResponse(
        Long id,
        Long targetId,
        String symbol,
        String title,
        String body,
        String status,
        Instant dueAt,
        String sourceUrl,
        String linkedThemeName,
        String decisionAction,
        BigDecimal plannedPrice,
        BigDecimal plannedQuantity,
        BigDecimal actualPrice,
        Double outcomePercent,
        String reviewSummary,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
