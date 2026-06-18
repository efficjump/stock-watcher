package com.stockwatcher.service;

public record ThemeAiCandidate(
        String symbol,
        String name,
        Double themeRelevanceScore,
        String catalyst,
        String reason
) {
}
