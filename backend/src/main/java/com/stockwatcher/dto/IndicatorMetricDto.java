package com.stockwatcher.dto;

public record IndicatorMetricDto(
        String code,
        String name,
        Double trainAccuracy,
        Double testAccuracy,
        Integer trainSignals,
        Integer testSignals,
        Double averageScore,
        Double stabilityScore,
        Double effectivenessScore,
        String verdict
) {
}
