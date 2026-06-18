package com.stockwatcher.dto;

import java.util.List;

public record TradePlanDto(
        String nowAction,
        String nowActionLabel,
        String marketBias,
        String buyTiming,
        String sellTiming,
        Double entryFrom,
        Double entryTo,
        Double stopLoss,
        Double takeProfit1,
        Double takeProfit2,
        Double trailingStop,
        Double riskReward,
        String invalidation,
        String riskNote,
        List<String> reasons
) {
}
