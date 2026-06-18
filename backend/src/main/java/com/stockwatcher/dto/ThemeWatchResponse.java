package com.stockwatcher.dto;

import java.time.Instant;

public record ThemeWatchResponse(
        Long id,
        String name,
        String query,
        boolean enabled,
        int refreshIntervalSeconds,
        int maxRecommendations,
        String lastSummary,
        Double lastSentimentScore,
        Double lastOpportunityScore,
        Integer lastRecommendationCount,
        Instant lastCollectedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
