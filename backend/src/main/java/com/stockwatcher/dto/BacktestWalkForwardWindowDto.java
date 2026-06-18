package com.stockwatcher.dto;

import java.time.LocalDate;

public record BacktestWalkForwardWindowDto(
        LocalDate start,
        LocalDate end,
        Double returnPercent,
        Double benchmarkReturnPercent,
        Double excessReturnPercent,
        Double maxDrawdownPercent,
        Integer trades
) {
}
