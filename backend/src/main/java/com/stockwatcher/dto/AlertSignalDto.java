package com.stockwatcher.dto;

import java.time.Instant;

public record AlertSignalDto(
        String id,
        String severity,
        String title,
        String message,
        String symbol,
        String themeName,
        Double score,
        Instant createdAt
) {
}
