package com.stockwatcher.dto;

import java.time.Instant;

public record SystemSettingResponse(
        String key,
        String value,
        String description,
        Instant createdAt,
        Instant updatedAt
) {
}
