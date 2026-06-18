package com.stockwatcher.dto;

import java.time.Instant;

public record IndicatorSettingResponse(
        Long id,
        Long indicatorDefinitionId,
        String code,
        String name,
        String category,
        String description,
        boolean enabled,
        double weight,
        String paramsJson,
        String defaultParamsJson,
        Instant createdAt,
        Instant updatedAt
) {
}
