package com.stockwatcher.service;

import java.util.List;

public record ThemeArticleImpact(
        Integer articleIndex,
        String title,
        String url,
        Double impactScore,
        String impactLabel,
        String reason,
        List<String> affectedSymbols
) {
}
