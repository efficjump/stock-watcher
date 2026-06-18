package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AssetPositionResponse(
        Long id,
        Long targetId,
        String symbol,
        String name,
        String currency,
        boolean hasPosition,
        boolean active,
        BigDecimal quantity,
        BigDecimal averagePrice,
        BigDecimal currentPrice,
        BigDecimal investedAmount,
        BigDecimal marketValue,
        BigDecimal unrealizedProfitAmount,
        Double unrealizedProfitPercent,
        BigDecimal stopLossPrice,
        Double stopLossGapPercent,
        BigDecimal takeProfitPrice,
        Double takeProfitGapPercent,
        BigDecimal addBuyPrice,
        Double addBuyGapPercent,
        BigDecimal maxAdditionalBuyAmount,
        Double targetWeightPercent,
        Double riskBudgetPercent,
        Double trailingStopPercent,
        String positionStatus,
        String managementSignal,
        String managementSummary,
        List<String> actionItems,
        String note,
        Instant createdAt,
        Instant updatedAt
) {
}
