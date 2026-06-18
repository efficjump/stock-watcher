package com.stockwatcher.service;

public record MarketSearchResult(
        String symbol,
        String name,
        String exchangeName,
        String quoteType
) {
}
