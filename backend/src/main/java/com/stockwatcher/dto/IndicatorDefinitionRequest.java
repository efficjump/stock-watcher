package com.stockwatcher.dto;

import jakarta.validation.constraints.NotBlank;

public record IndicatorDefinitionRequest(
        @NotBlank String code,
        @NotBlank String name,
        String category,
        String description,
        String defaultParamsJson,
        Boolean enabled
) {
}
