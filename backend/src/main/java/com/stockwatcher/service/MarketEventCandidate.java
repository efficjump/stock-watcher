package com.stockwatcher.service;

import java.time.Instant;

public record MarketEventCandidate(
        String title,
        String category,
        String tone,
        Double impactScore,
        Instant eventAt,
        String sourceUrl,
        String source,
        String generatedBy
) {
}
