package com.stockwatcher.dto;

public record StrategyTuningItemDto(
        String indicatorCode,
        String indicatorName,
        String action,
        boolean currentEnabled,
        boolean suggestedEnabled,
        double currentWeight,
        double suggestedWeight,
        Double effectivenessScore,
        String reason
) {
}
