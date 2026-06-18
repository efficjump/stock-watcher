package com.stockwatcher.dto;

import java.time.Instant;

public record CandidateInsightDto(
        String symbol,
        String name,
        String themeName,
        boolean registered,
        int detections,
        Double averageThemeRelevanceScore,
        Double bestSignalScore,
        Integer bestRecommendationLevel,
        String recommendationAction,
        String reason,
        Instant firstSeenAt,
        Instant lastSeenAt
) {
}
