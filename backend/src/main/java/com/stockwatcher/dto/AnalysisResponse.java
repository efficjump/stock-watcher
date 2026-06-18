package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AnalysisResponse(
        Long targetId,
        String symbol,
        BigDecimal price,
        Double changePercent,
        Integer recommendationLevel,
        String recommendationAction,
        Double signalScore,
        Double confidence,
        String summary,
        TradePlanDto tradePlan,
        AssetPositionInsightDto assetInsight,
        String aiInsight,
        String chartRange,
        String chartInterval,
        Instant analyzedAt,
        List<IndicatorSignalDto> indicators
) {
}
