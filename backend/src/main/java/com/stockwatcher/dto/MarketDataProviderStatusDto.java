package com.stockwatcher.dto;

import java.time.Instant;

public record MarketDataProviderStatusDto(
        String providerKey,
        String providerName,
        String providerUrl,
        String status,
        long successCount,
        long failureCount,
        Long lastLatencyMs,
        Instant lastCheckedAt,
        String lastError
) {
}
