package com.stockwatcher.dto;

public record IndicatorSignalDto(
        String code,
        String name,
        String recommendation,
        Double value,
        Double score,
        Double confidence,
        String explanation
) {
}
