package com.stockwatcher.dto;

import java.time.Instant;
import java.util.List;

public record ThemeNewsItemDto(
        String title,
        String source,
        String url,
        Instant publishedAt,
        String snippet,
        String matchedSymbol,
        String themeName,
        String impactLabel,
        Double impactScore,
        String impactReason,
        List<String> affectedSymbols,
        Double sourceTrustScore,
        String sourceTrustLabel,
        String clusterKey,
        Integer clusterSize,
        Boolean duplicate
) {
}
