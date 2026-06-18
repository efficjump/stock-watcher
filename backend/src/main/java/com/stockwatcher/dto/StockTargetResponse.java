package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record StockTargetResponse(
        Long id,
        String symbol,
        String name,
        String exchangeName,
        String currency,
        boolean active,
        int refreshIntervalSeconds,
        String chartRange,
        String chartInterval,
        String note,
        BigDecimal lastPrice,
        Double lastChangePercent,
        Integer lastRecommendationLevel,
        String lastRecommendationAction,
        Instant lastAnalyzedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
