package com.stockwatcher.service;

import java.time.Instant;

public record ThemeNewsArticle(
        String title,
        String source,
        String url,
        Instant publishedAt,
        String snippet,
        String matchedSymbol
) {
    public String searchableText() {
        return "%s %s %s".formatted(
                title == null ? "" : title,
                source == null ? "" : source,
                snippet == null ? "" : snippet
        );
    }
}
