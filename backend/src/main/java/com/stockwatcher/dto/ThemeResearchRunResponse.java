package com.stockwatcher.dto;

import java.time.Instant;
import java.util.List;

public record ThemeResearchRunResponse(
        Long id,
        Long themeId,
        String themeName,
        String query,
        String summary,
        Double sentimentScore,
        Double opportunityScore,
        List<String> keyDrivers,
        List<String> risks,
        List<ThemeNewsItemDto> articles,
        List<ThemeStockRecommendationDto> recommendations,
        Instant createdAt
) {
}
