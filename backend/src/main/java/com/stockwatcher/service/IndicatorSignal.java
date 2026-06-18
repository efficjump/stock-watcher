package com.stockwatcher.service;

public record IndicatorSignal(
        String code,
        String name,
        String recommendation,
        Double value,
        double score,
        double confidence,
        String explanation
) {
}
