package com.stockwatcher.dto;

import java.time.Instant;
import java.util.List;

public record StrategyTuningRunResponse(
        Long id,
        Long targetId,
        String symbol,
        String summary,
        boolean applied,
        Instant appliedAt,
        Instant createdAt,
        String aiInsight,
        List<StrategyTuningItemDto> recommendations
) {
}
