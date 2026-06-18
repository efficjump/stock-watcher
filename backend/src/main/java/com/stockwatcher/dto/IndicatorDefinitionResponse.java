package com.stockwatcher.dto;

import java.time.Instant;

public record IndicatorDefinitionResponse(
        Long id,
        String code,
        String name,
        String category,
        String description,
        String defaultParamsJson,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
) {
}
