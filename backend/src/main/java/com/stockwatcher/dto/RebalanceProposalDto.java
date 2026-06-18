package com.stockwatcher.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RebalanceProposalDto(
        BigDecimal portfolioValue,
        BigDecimal availableCash,
        Double totalDriftPercent,
        List<RebalanceItemDto> items,
        List<String> notes,
        Instant createdAt
) {
}
