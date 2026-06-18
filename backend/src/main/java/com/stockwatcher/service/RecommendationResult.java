package com.stockwatcher.service;

import com.stockwatcher.domain.RecommendationAction;

import java.util.List;

public record RecommendationResult(
        int level,
        RecommendationAction action,
        double signalScore,
        double confidence,
        String summary,
        List<IndicatorSignal> indicators
) {
}
