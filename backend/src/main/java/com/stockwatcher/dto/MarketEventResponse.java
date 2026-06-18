package com.stockwatcher.dto;

import java.time.Instant;

public record MarketEventResponse(
        Long id,
        Long targetId,
        String symbol,
        String title,
        String category,
        String tone,
        Double impactScore,
        Instant eventAt,
        String sourceUrl,
        String source,
        String generatedBy,
        Instant createdAt,
        Instant updatedAt
) {
}
