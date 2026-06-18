package com.stockwatcher.service;

import java.util.List;

public record ThemeAiResearchResult(
        String summary,
        Double marketSentimentScore,
        Double opportunityScore,
        List<String> keyDrivers,
        List<String> risks,
        List<ThemeArticleImpact> articleImpacts,
        List<ThemeAiCandidate> candidates
) {
}
