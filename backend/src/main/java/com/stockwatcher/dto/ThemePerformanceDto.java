package com.stockwatcher.dto;

public record ThemePerformanceDto(
        Long themeId,
        String themeName,
        int runCount,
        int candidateCount,
        Double averageSentimentScore,
        Double averageOpportunityScore,
        Double buySignalRate,
        String topSymbol,
        Double topReturnPercent
) {
}
