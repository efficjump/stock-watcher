package com.stockwatcher.dto;

import java.time.Instant;

public record AlertActionItemDto(
        Long id,
        String alertKey,
        String severity,
        String symbol,
        String themeName,
        String title,
        String message,
        Double score,
        String status,
        String actionNote,
        Long linkedMemoId,
        Instant alertCreatedAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
