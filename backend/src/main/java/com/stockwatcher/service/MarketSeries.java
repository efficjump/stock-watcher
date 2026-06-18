package com.stockwatcher.service;

import com.stockwatcher.dto.CandleDto;

import java.math.BigDecimal;
import java.util.List;

public record MarketSeries(
        String symbol,
        String exchangeName,
        String currency,
        BigDecimal regularMarketPrice,
        BigDecimal previousClose,
        Double regularMarketChangePercent,
        List<CandleDto> candles
) {
}
