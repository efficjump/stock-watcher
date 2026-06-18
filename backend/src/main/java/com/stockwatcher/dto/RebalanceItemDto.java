package com.stockwatcher.dto;

import java.math.BigDecimal;

public record RebalanceItemDto(
        Long targetId,
        String symbol,
        BigDecimal currentValue,
        Double currentWeightPercent,
        Double targetWeightPercent,
        BigDecimal targetValue,
        BigDecimal tradeAmount,
        String action,
        String reason
) {
}
