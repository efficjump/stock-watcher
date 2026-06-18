package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.util.List;

public record PortfolioDashboardDto(
        BigDecimal investedAmount,
        BigDecimal marketValue,
        BigDecimal unrealizedProfitAmount,
        Double unrealizedProfitPercent,
        Double riskScore,
        List<PortfolioExposureDto> exposures,
        List<AlertSignalDto> alerts,
        List<AlertActionItemDto> actionItems,
        List<CandidateInsightDto> promotionCandidates,
        List<ThemePerformanceDto> themePerformance
) {
}
