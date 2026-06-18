package com.stockwatcher.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

public record AssetPositionRequest(
        @DecimalMin(value = "0.0", inclusive = true, message = "보유 수량은 0 이상이어야 합니다.")
        BigDecimal quantity,

        @DecimalMin(value = "0.0", inclusive = true, message = "평균단가는 0 이상이어야 합니다.")
        BigDecimal averagePrice,

        @DecimalMin(value = "0.0", inclusive = false, message = "손절가는 0보다 커야 합니다.")
        BigDecimal stopLossPrice,

        @DecimalMin(value = "0.0", inclusive = false, message = "익절가는 0보다 커야 합니다.")
        BigDecimal takeProfitPrice,

        @DecimalMin(value = "0.0", inclusive = false, message = "추가매수 기준가는 0보다 커야 합니다.")
        BigDecimal addBuyPrice,

        @DecimalMin(value = "0.0", inclusive = true, message = "추가매수 한도는 0 이상이어야 합니다.")
        BigDecimal maxAdditionalBuyAmount,

        @Min(value = 0, message = "목표 비중은 0 이상이어야 합니다.")
        @Max(value = 100, message = "목표 비중은 100 이하이어야 합니다.")
        Double targetWeightPercent,

        @Min(value = 0, message = "리스크 한도는 0 이상이어야 합니다.")
        @Max(value = 100, message = "리스크 한도는 100 이하이어야 합니다.")
        Double riskBudgetPercent,

        @Min(value = 0, message = "추적 손절 비율은 0 이상이어야 합니다.")
        @Max(value = 100, message = "추적 손절 비율은 100 이하이어야 합니다.")
        Double trailingStopPercent,

        Boolean active,
        String note
) {
}
