package com.stockwatcher.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record IndicatorSettingRequest(
        @NotNull Long indicatorDefinitionId,
        Boolean enabled,
        @DecimalMin("0.0") @DecimalMax("5.0") Double weight,
        String paramsJson
) {
}
