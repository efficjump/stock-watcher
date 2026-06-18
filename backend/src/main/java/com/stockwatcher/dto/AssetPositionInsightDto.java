package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.util.List;

public record AssetPositionInsightDto(
        boolean hasPosition,
        BigDecimal quantity,
        BigDecimal averagePrice,
        BigDecimal investedAmount,
        BigDecimal marketValue,
        BigDecimal unrealizedProfitAmount,
        Double unrealizedProfitPercent,
        BigDecimal stopLossPrice,
        BigDecimal takeProfitPrice,
        BigDecimal addBuyPrice,
        String actionLabel,
        String riskLevel,
        String summary,
        List<String> actionItems
) {
}
