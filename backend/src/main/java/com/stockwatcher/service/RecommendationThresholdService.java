package com.stockwatcher.service;

import org.springframework.stereotype.Service;

@Service
public class RecommendationThresholdService {
    private final SystemSettingService settings;

    public RecommendationThresholdService(SystemSettingService settings) {
        this.settings = settings;
    }

    public RecommendationThresholds current() {
        double sell = bounded("analysis.sellScoreThreshold", -0.2, -0.95, -0.01);
        double strongSell = bounded("analysis.strongSellScoreThreshold", -0.55, -1.0, sell - 0.01);
        double watchSell = bounded("analysis.watchSellScoreThreshold", -0.15, sell + 0.01, -0.01);
        double buy = bounded("analysis.buyScoreThreshold", 0.2, 0.01, 0.95);
        double strongBuy = bounded("analysis.strongBuyScoreThreshold", 0.55, buy + 0.01, 1.0);
        double watchBuy = bounded("analysis.watchBuyScoreThreshold", 0.15, 0.01, buy - 0.01);
        double confidence = bounded("analysis.strongSignalConfidenceThreshold", 0.35, 0.05, 0.95);
        return new RecommendationThresholds(strongSell, sell, watchSell, watchBuy, buy, strongBuy, confidence);
    }

    private double bounded(String key, double fallback, double min, double max) {
        double parsed = settings.value(key)
                .map(value -> parse(value, fallback))
                .orElse(fallback);
        return Math.max(min, Math.min(max, parsed));
    }

    private double parse(String value, double fallback) {
        try {
            return Double.parseDouble(value.trim());
        } catch (RuntimeException exception) {
            return fallback;
        }
    }
}
