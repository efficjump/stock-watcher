package com.stockwatcher.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record BacktestResponse(
        Long id,
        Long targetId,
        String symbol,
        LocalDate trainStart,
        LocalDate trainEnd,
        LocalDate testStart,
        LocalDate testEnd,
        Double startingCapital,
        Double finalCapital,
        Double profitAmount,
        Double returnPercent,
        String benchmarkSymbol,
        Double benchmarkReturnPercent,
        Double excessReturnPercent,
        Double maxDrawdownPercent,
        Double sharpeRatio,
        Double tradeCostAmount,
        Double walkForwardScore,
        Double winRate,
        Integer trades,
        String bestIndicatorCode,
        String bestIndicatorName,
        Double bestIndicatorAccuracy,
        Double bestIndicatorEffectiveness,
        String resultSummary,
        String aiRecommendation,
        Instant createdAt,
        List<IndicatorMetricDto> metrics,
        List<BacktestWalkForwardWindowDto> walkForwardWindows
) {
}
