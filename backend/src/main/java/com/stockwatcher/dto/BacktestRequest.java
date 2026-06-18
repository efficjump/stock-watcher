package com.stockwatcher.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record BacktestRequest(
        @NotNull LocalDate trainStart,
        @NotNull LocalDate trainEnd,
        @NotNull LocalDate testStart,
        @NotNull LocalDate testEnd,
        @Positive Double startingCapital,
        Double feeRatePercent,
        Double slippageRatePercent,
        String benchmarkSymbol,
        Boolean includeAi
) {
}
