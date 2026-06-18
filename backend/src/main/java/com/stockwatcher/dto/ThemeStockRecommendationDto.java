package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.util.List;

public record ThemeStockRecommendationDto(
        String symbol,
        String name,
        boolean registered,
        BigDecimal price,
        Double changePercent,
        Integer recommendationLevel,
        String recommendationAction,
        Double signalScore,
        Double confidence,
        Double themeRelevanceScore,
        String catalyst,
        String reason,
        List<String> topSignals
) {
}
