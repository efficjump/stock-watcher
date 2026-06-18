package com.stockwatcher.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record StockTargetRequest(
        @NotBlank String symbol,
        String name,
        String exchangeName,
        String currency,
        Boolean active,
        @Min(10) @Max(86400) Integer refreshIntervalSeconds,
        String chartRange,
        String chartInterval,
        String note
) {
}
