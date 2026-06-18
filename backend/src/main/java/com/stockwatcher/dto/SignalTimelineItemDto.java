package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SignalTimelineItemDto(
        String id,
        Long targetId,
        String symbol,
        String severity,
        String direction,
        String action,
        String actionLabel,
        String title,
        String message,
        String chartRange,
        String chartInterval,
        BigDecimal price,
        Double changePercent,
        Double score,
        Double confidence,
        Integer recommendationLevel,
        Instant createdAt
) {
}
