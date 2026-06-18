package com.stockwatcher.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record MarketEventRequest(
        Long targetId,
        String symbol,
        @NotBlank String title,
        String category,
        String tone,
        Double impactScore,
        Instant eventAt,
        String sourceUrl,
        String source
) {
}
