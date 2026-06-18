package com.stockwatcher.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.RecommendationAction;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.dto.CandleDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IndicatorCalculatorServiceTest {
    private static final String SURGE_PARAMS = "{\"lookback\":80,\"confirmationLookback\":10,\"minSamples\":24,\"volumeLookback\":40,\"sensitivity\":2.4,\"volumeWeight\":0.18,\"breakoutWeight\":0.26,\"continuationWeight\":0.18,\"reversalPenalty\":0.35,\"confirmationFloor\":0.25,\"unconfirmedSessionWeight\":0.12,\"extremeMoveScoreFloor\":0.85,\"defaultWeight\":5.0}";

    private final RecommendationThresholdService thresholdService = mock(RecommendationThresholdService.class);
    private final IndicatorCalculatorService calculator = new IndicatorCalculatorService(new ObjectMapper(), thresholdService);

    @BeforeEach
    void setUp() {
        when(thresholdService.current()).thenReturn(new RecommendationThresholds(-0.55, -0.20, -0.15, 0.15, 0.20, 0.55, 0.35));
    }

    @Test
    void sessionSurgeBreakoutIsNotDilutedIntoHold() {
        List<CandleDto> candles = stableThenBreakoutCandles();
        MarketSeries series = new MarketSeries(
                "035420.KS",
                "KSC",
                "KRW",
                BigDecimal.valueOf(124),
                BigDecimal.valueOf(100),
                24.0,
                candles
        );

        RecommendationResult result = calculator.analyze(series, defaultSettings());
        IndicatorSignal surge = signal(result, "ADAPTIVE_SURGE");

        assertThat(surge.score()).isGreaterThan(0.85);
        assertThat(result.signalScore()).isGreaterThanOrEqualTo(0.20);
        assertThat(result.action()).isIn(RecommendationAction.BUY, RecommendationAction.STRONG_BUY);
    }

    @Test
    void ordinaryMoveDoesNotBecomeSurgeSignal() {
        List<CandleDto> candles = ordinaryCandles();
        MarketSeries series = new MarketSeries(
                "035420.KS",
                "KSC",
                "KRW",
                BigDecimal.valueOf(101.3),
                BigDecimal.valueOf(100),
                1.3,
                candles
        );

        RecommendationResult result = calculator.analyze(series, List.of(setting("ADAPTIVE_SURGE", "Adaptive Surge", "EVENT", SURGE_PARAMS, 5.0)));
        IndicatorSignal surge = signal(result, "ADAPTIVE_SURGE");

        assertThat(Math.abs(surge.score())).isLessThan(0.15);
        assertThat(result.action()).isEqualTo(RecommendationAction.HOLD);
    }

    private List<StockIndicatorSetting> defaultSettings() {
        return List.of(
                setting("ADAPTIVE_SURGE", "Adaptive Surge", "EVENT", SURGE_PARAMS, 5.0),
                setting("ADX", "ADX", "TREND", "{\"period\":14}", 1.0),
                setting("ATR", "ATR Efficiency", "VOLATILITY", "{\"period\":14}", 1.0),
                setting("BOLLINGER", "Bollinger Bands", "VOLATILITY", "{\"period\":20,\"deviation\":2.0}", 1.0),
                setting("CCI", "CCI", "MOMENTUM", "{\"period\":20}", 1.0),
                setting("DONCHIAN", "Donchian Channel", "TREND", "{\"period\":20}", 1.0),
                setting("EMA_CROSS", "EMA Cross", "TREND", "{\"shortPeriod\":12,\"longPeriod\":26}", 1.0),
                setting("MACD", "MACD", "TREND", "{\"fast\":12,\"slow\":26,\"signal\":9}", 1.0),
                setting("MFI", "MFI", "VOLUME", "{\"period\":14}", 1.0),
                setting("MOMENTUM", "Momentum", "MOMENTUM", "{\"period\":10}", 1.0),
                setting("OBV", "OBV", "VOLUME", "{\"lookback\":14}", 1.0),
                setting("ROC", "ROC", "MOMENTUM", "{\"period\":12}", 1.0),
                setting("RSA", "RSA", "MOMENTUM", "{\"shortPeriod\":7,\"longPeriod\":28}", 1.0),
                setting("RSI", "RSI", "MOMENTUM", "{\"period\":14,\"oversold\":30,\"overbought\":70}", 1.0),
                setting("SMA_CROSS", "SMA Cross", "TREND", "{\"shortPeriod\":20,\"longPeriod\":50}", 1.0),
                setting("STOCHASTIC", "Stochastic", "MOMENTUM", "{\"period\":14,\"oversold\":20,\"overbought\":80}", 1.0),
                setting("VWAP_DEVIATION", "VWAP Deviation", "VOLUME", "{\"period\":30}", 1.0),
                setting("WILLIAMS_R", "Williams %R", "MOMENTUM", "{\"period\":14}", 1.0)
        );
    }

    private StockIndicatorSetting setting(String code, String name, String category, String defaultParamsJson, double weight) {
        IndicatorDefinition definition = new IndicatorDefinition();
        definition.setCode(code);
        definition.setName(name);
        definition.setCategory(category);
        definition.setDescription(name);
        definition.setDefaultParamsJson(defaultParamsJson);
        definition.setEnabled(true);

        StockIndicatorSetting setting = new StockIndicatorSetting();
        setting.setIndicatorDefinition(definition);
        setting.setEnabled(true);
        setting.setWeight(weight);
        setting.setParamsJson("{}");
        return setting;
    }

    private IndicatorSignal signal(RecommendationResult result, String code) {
        return result.indicators().stream()
                .filter(signal -> code.equals(signal.code()))
                .findFirst()
                .orElseThrow();
    }

    private List<CandleDto> stableThenBreakoutCandles() {
        List<CandleDto> candles = ordinaryCandles();
        CandleDto previous = candles.get(candles.size() - 2);
        candles.set(candles.size() - 1, candle(previous.time().plusSeconds(60), 123.0, 125.0, 122.5, 124.0, 8_500L));
        return candles;
    }

    private List<CandleDto> ordinaryCandles() {
        List<CandleDto> candles = new ArrayList<>();
        Instant start = Instant.parse("2026-06-08T00:00:00Z");
        for (int i = 0; i < 120; i++) {
            double drift = i * 0.01;
            double wave = Math.sin(i / 5.0) * 0.12;
            double close = 100 + drift + wave;
            candles.add(candle(start.plusSeconds(i * 60L), close - 0.03, close + 0.18, close - 0.18, close, 1_000L + (i % 7) * 20L));
        }
        return candles;
    }

    private CandleDto candle(Instant time, double open, double high, double low, double close, long volume) {
        return new CandleDto(time, open, high, low, close, volume);
    }
}
