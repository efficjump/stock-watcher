package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.RecommendationAction;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.dto.CandleDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

@Service
public class IndicatorCalculatorService {
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final RecommendationThresholdService thresholdService;
    private final ThreadLocal<RecommendationThresholds> thresholdContext = new ThreadLocal<>();

    public IndicatorCalculatorService(ObjectMapper objectMapper, RecommendationThresholdService thresholdService) {
        this.objectMapper = objectMapper;
        this.thresholdService = thresholdService;
    }

    public RecommendationResult analyze(MarketSeries series, List<StockIndicatorSetting> settings) {
        if (series == null) {
            return analyze((List<CandleDto>) null, settings);
        }
        return analyze(series.candles(), settings, MarketContext.from(series));
    }

    public RecommendationResult analyze(List<CandleDto> candles, List<StockIndicatorSetting> settings) {
        return analyze(candles, settings, MarketContext.empty());
    }

    private RecommendationResult analyze(List<CandleDto> candles, List<StockIndicatorSetting> settings, MarketContext marketContext) {
        if (candles == null || candles.size() < 2) {
            return new RecommendationResult(
                    3,
                    RecommendationAction.HOLD,
                    0,
                    0,
                    "분석에 필요한 가격 데이터가 충분하지 않습니다.",
                    List.of()
            );
        }

        RecommendationThresholds thresholds = thresholdService.current();
        thresholdContext.set(thresholds);
        try {
        List<CandleDto> sortedCandles = candles.stream()
                .filter(candle -> candle.close() != null)
                .sorted(Comparator.comparing(CandleDto::time))
                .toList();

        List<IndicatorSignal> signals = new ArrayList<>();
        double weightedScore = 0;
        double totalWeight = 0;
        int bullish = 0;
        int bearish = 0;

        for (StockIndicatorSetting setting : settings) {
            if (!setting.isEnabled() || !setting.getIndicatorDefinition().isEnabled() || setting.getWeight() <= 0) {
                continue;
            }

            IndicatorSignal signal = calculate(sortedCandles, setting, marketContext);
            signals.add(signal);
            weightedScore += signal.score() * setting.getWeight();
            totalWeight += setting.getWeight();

            if (thresholds.isBullishSignal(signal.score())) {
                bullish++;
            } else if (thresholds.isBearishSignal(signal.score())) {
                bearish++;
            }
        }

        if (signals.isEmpty() || totalWeight == 0) {
            return new RecommendationResult(
                    3,
                    RecommendationAction.HOLD,
                    0,
                    0.1,
                    "활성화된 분석 도구가 없어 중립 의견만 제공합니다.",
                    signals
            );
        }

        double score = clamp(weightedScore / totalWeight, -1, 1);
        int level = thresholds.level(score);
        RecommendationAction action = thresholds.action(score);
        double agreement = Math.max(bullish, bearish) / (double) Math.max(1, signals.size());
        double confidence = clamp((Math.abs(score) * 0.65) + (agreement * 0.35), 0.05, 0.98);
        String summary = summary(thresholds, score, confidence, bullish, bearish, signals.size());

        return new RecommendationResult(level, action, round(score), round(confidence), summary, signals);
        } finally {
            thresholdContext.remove();
        }
    }

    public IndicatorSignal calculate(List<CandleDto> candles, StockIndicatorSetting setting) {
        return calculate(candles, setting, MarketContext.empty());
    }

    private IndicatorSignal calculate(List<CandleDto> candles, StockIndicatorSetting setting, MarketContext marketContext) {
        IndicatorDefinition definition = setting.getIndicatorDefinition();
        Map<String, Object> params = mergedParams(definition.getDefaultParamsJson(), setting.getParamsJson());
        String code = definition.getCode().toUpperCase(Locale.ROOT);

        return switch (code) {
            case "ADAPTIVE_SURGE" -> adaptiveSurge(candles, definition, params, marketContext);
            case "RSI" -> rsi(candles, definition, params);
            case "RSA" -> rsa(candles, definition, params);
            case "SMA_CROSS" -> movingAverageCross(candles, definition, params, false);
            case "EMA_CROSS" -> movingAverageCross(candles, definition, params, true);
            case "MACD" -> macd(candles, definition, params);
            case "BOLLINGER" -> bollinger(candles, definition, params);
            case "STOCHASTIC" -> stochastic(candles, definition, params);
            case "ATR" -> atrSignal(candles, definition, params);
            case "ADX" -> adx(candles, definition, params);
            case "OBV" -> obv(candles, definition, params);
            case "MOMENTUM" -> momentum(candles, definition, params);
            case "ROC" -> rocSignal(candles, definition, params);
            case "CCI" -> cci(candles, definition, params);
            case "WILLIAMS_R" -> williamsR(candles, definition, params);
            case "MFI" -> mfi(candles, definition, params);
            case "VWAP_DEVIATION" -> vwapDeviation(candles, definition, params);
            case "DONCHIAN" -> donchian(candles, definition, params);
            default -> neutral(definition, "이 지표 정의는 DB에 등록되어 있지만 계산 엔진이 아직 연결되지 않았습니다.");
        };
    }

    private IndicatorSignal adaptiveSurge(
            List<CandleDto> candles,
            IndicatorDefinition definition,
            Map<String, Object> params,
            MarketContext marketContext
    ) {
        int lookback = Math.max(20, intParam(params, "lookback", 80));
        int confirmationLookback = Math.max(2, intParam(params, "confirmationLookback", 10));
        int minSamples = Math.max(12, intParam(params, "minSamples", 24));
        int volumeLookback = Math.max(10, intParam(params, "volumeLookback", 40));
        double sensitivity = Math.max(0.1, doubleParam(params, "sensitivity", 2.4));
        double volumeWeight = clamp(doubleParam(params, "volumeWeight", 0.18), 0, 1);
        double breakoutWeight = clamp(doubleParam(params, "breakoutWeight", 0.26), 0, 1);
        double continuationWeight = clamp(doubleParam(params, "continuationWeight", 0.18), 0, 1);
        double reversalPenalty = clamp(doubleParam(params, "reversalPenalty", 0.35), 0, 1);
        double confirmationFloor = clamp(doubleParam(params, "confirmationFloor", 0.25), 0, 1);
        double unconfirmedSessionWeight = clamp(doubleParam(params, "unconfirmedSessionWeight", 0.12), 0, 1);
        double extremeMoveScoreFloor = clamp(doubleParam(params, "extremeMoveScoreFloor", 0.85), 0, 1);

        List<Double> closes = closes(candles);
        if (closes.size() < 3) {
            return insufficient(definition);
        }

        Double oneBarMove = returnFrom(closes, 1);
        Double confirmationMove = returnFrom(closes, Math.min(confirmationLookback, closes.size() - 1));
        Double sessionMove = marketContext.sessionReturn();
        Double effectiveMove = strongestMove(sessionMove, confirmationMove, oneBarMove);
        if (!finite(effectiveMove) || Math.abs(effectiveMove) == 0) {
            return neutral(definition, "가격 급변을 판단할 유효한 변동 데이터가 없습니다.");
        }

        int direction = effectiveMove > 0 ? 1 : -1;
        RobustStats moveStats = robustStats(adaptiveReturnSamples(closes, lookback, confirmationLookback));
        if (moveStats.count() < minSamples) {
            return insufficient(definition);
        }

        double moveScore = adaptiveMagnitudeScore(Math.abs(effectiveMove), moveStats, sensitivity);
        double volumeScore = adaptiveVolumeScore(candles, volumeLookback, sensitivity);
        double breakoutScore = adaptiveBreakoutScore(candles, lookback, direction, moveStats, sensitivity);
        double continuationScore = continuationScore(confirmationMove, direction, moveStats, sensitivity);
        double oppositeContinuation = isOpposite(confirmationMove, direction)
                ? adaptiveMagnitudeScore(Math.abs(confirmationMove), moveStats, sensitivity)
                : 0;
        double confirmationPresence = Math.max(volumeScore, Math.max(breakoutScore, continuationScore));
        if (isSessionDominant(effectiveMove, sessionMove)
                && moveScore < extremeMoveScoreFloor
                && confirmationPresence < confirmationFloor) {
            double confirmationRatio = confirmationFloor == 0 ? 1 : confirmationPresence / confirmationFloor;
            moveScore *= unconfirmedSessionWeight + (1 - unconfirmedSessionWeight) * confirmationRatio;
        }

        double confirmationBoost = 1
                + volumeWeight * volumeScore
                + breakoutWeight * breakoutScore
                + continuationWeight * continuationScore;
        double scoreMagnitude = clamp((moveScore * confirmationBoost) - (reversalPenalty * oppositeContinuation), 0, 1);
        double score = direction * scoreMagnitude;
        String explanation = "세션/단기 가격 이동이 최근 변동 분포와 거래량, 돌파, 지속성 대비 비정상적인지 평가했습니다.";
        return signal(definition, effectiveMove * 100, score, explanation);
    }

    private IndicatorSignal rsi(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        double oversold = doubleParam(params, "oversold", 30);
        double overbought = doubleParam(params, "overbought", 70);
        Double value = calculateRsi(closes(candles), period);
        if (value == null) {
            return insufficient(definition);
        }
        double score;
        if (value < oversold) {
            score = clamp((oversold - value) / oversold + 0.25, 0, 1);
        } else if (value > overbought) {
            score = -clamp((value - overbought) / (100 - overbought) + 0.25, 0, 1);
        } else {
            score = clamp((50 - value) / 70, -0.25, 0.25);
        }
        return signal(definition, value, score, "RSI " + format(value) + " 기준으로 과매수/과매도 압력을 평가했습니다.");
    }

    private IndicatorSignal rsa(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int shortPeriod = intParam(params, "shortPeriod", 7);
        int longPeriod = intParam(params, "longPeriod", 28);
        List<Double> closes = closes(candles);
        Double shortRoc = roc(closes, shortPeriod);
        Double longRoc = roc(closes, longPeriod);
        if (shortRoc == null || longRoc == null) {
            return insufficient(definition);
        }
        double acceleration = shortRoc - longRoc;
        double score = clamp(acceleration * 4, -1, 1);
        return signal(definition, acceleration, score, "단기 상대 강도가 장기 흐름보다 얼마나 빠르게 변하는지 평가했습니다.");
    }

    private IndicatorSignal movingAverageCross(
            List<CandleDto> candles,
            IndicatorDefinition definition,
            Map<String, Object> params,
            boolean exponential
    ) {
        int shortPeriod = intParam(params, "shortPeriod", exponential ? 12 : 20);
        int longPeriod = intParam(params, "longPeriod", exponential ? 26 : 50);
        List<Double> closes = closes(candles);
        Double shortValue = exponential ? lastEma(closes, shortPeriod) : sma(closes, shortPeriod);
        Double longValue = exponential ? lastEma(closes, longPeriod) : sma(closes, longPeriod);
        if (shortValue == null || longValue == null) {
            return insufficient(definition);
        }
        double latest = closes.get(closes.size() - 1);
        double spread = (shortValue - longValue) / latest;
        double score = clamp(spread * 20, -1, 1);
        return signal(definition, spread * 100, score, "단기 평균과 장기 평균의 괴리를 추세 신호로 변환했습니다.");
    }

    private IndicatorSignal macd(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int fast = intParam(params, "fast", 12);
        int slow = intParam(params, "slow", 26);
        int signalPeriod = intParam(params, "signal", 9);
        List<Double> closes = closes(candles);
        if (closes.size() < slow + signalPeriod) {
            return insufficient(definition);
        }
        List<Double> fastEma = emaSeries(closes, fast);
        List<Double> slowEma = emaSeries(closes, slow);
        List<Double> macdLine = new ArrayList<>();
        for (int i = 0; i < closes.size(); i++) {
            Double fastValue = fastEma.get(i);
            Double slowValue = slowEma.get(i);
            if (fastValue != null && slowValue != null) {
                macdLine.add(fastValue - slowValue);
            }
        }
        Double macdValue = last(macdLine);
        Double signalValue = lastEma(macdLine, signalPeriod);
        if (macdValue == null || signalValue == null) {
            return insufficient(definition);
        }
        double histogram = macdValue - signalValue;
        double score = clamp(histogram / closes.get(closes.size() - 1) * 25, -1, 1);
        return signal(definition, histogram, score, "MACD 히스토그램으로 추세 전환 강도를 평가했습니다.");
    }

    private IndicatorSignal bollinger(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 20);
        double deviation = doubleParam(params, "deviation", 2.0);
        List<Double> closes = closes(candles);
        if (closes.size() < period) {
            return insufficient(definition);
        }
        List<Double> window = closes.subList(closes.size() - period, closes.size());
        double mean = average(window);
        double std = standardDeviation(window, mean);
        double upper = mean + deviation * std;
        double lower = mean - deviation * std;
        double close = closes.get(closes.size() - 1);
        double bandWidth = Math.max(upper - lower, close * 0.0001);
        double position = (close - mean) / bandWidth;
        double score = clamp(-position * 1.8, -1, 1);
        if (close < lower) {
            score = clamp(score + 0.35, -1, 1);
        } else if (close > upper) {
            score = clamp(score - 0.35, -1, 1);
        }
        return signal(definition, position, score, "가격이 볼린저 밴드 안에서 어느 위치에 있는지 평가했습니다.");
    }

    private IndicatorSignal stochastic(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        double oversold = doubleParam(params, "oversold", 20);
        double overbought = doubleParam(params, "overbought", 80);
        if (candles.size() < period) {
            return insufficient(definition);
        }
        List<CandleDto> window = candles.subList(candles.size() - period, candles.size());
        double high = window.stream().map(CandleDto::high).filter(v -> v != null).mapToDouble(Double::doubleValue).max().orElse(Double.NaN);
        double low = window.stream().map(CandleDto::low).filter(v -> v != null).mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
        double close = candles.get(candles.size() - 1).close();
        if (Double.isNaN(high) || Double.isNaN(low) || high == low) {
            return insufficient(definition);
        }
        double k = ((close - low) / (high - low)) * 100;
        double score;
        if (k < oversold) {
            score = clamp((oversold - k) / oversold + 0.2, 0, 1);
        } else if (k > overbought) {
            score = -clamp((k - overbought) / (100 - overbought) + 0.2, 0, 1);
        } else {
            score = clamp((50 - k) / 80, -0.25, 0.25);
        }
        return signal(definition, k, score, "스토캐스틱 %K로 단기 과열과 침체를 평가했습니다.");
    }

    private IndicatorSignal atrSignal(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        Double atr = atr(candles, period);
        if (atr == null || candles.size() <= period) {
            return insufficient(definition);
        }
        double close = candles.get(candles.size() - 1).close();
        double previous = candles.get(candles.size() - period).close();
        double trend = (close - previous) / previous;
        double volatility = Math.max(atr / close, 0.0001);
        double score = clamp(trend / (volatility * 3), -1, 1);
        double value = volatility * 100;
        return signal(definition, value, score, "ATR 변동성 대비 가격 이동의 방향성과 효율을 평가했습니다.");
    }

    private IndicatorSignal adx(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        if (candles.size() < period * 2 + 1) {
            return insufficient(definition);
        }
        List<Double> dxValues = new ArrayList<>();
        double plusDmSum = 0;
        double minusDmSum = 0;
        double trSum = 0;
        for (int i = 1; i < candles.size(); i++) {
            CandleDto current = candles.get(i);
            CandleDto previous = candles.get(i - 1);
            if (current.high() == null || current.low() == null || previous.high() == null || previous.low() == null) {
                continue;
            }
            double upMove = current.high() - previous.high();
            double downMove = previous.low() - current.low();
            double plusDm = upMove > downMove && upMove > 0 ? upMove : 0;
            double minusDm = downMove > upMove && downMove > 0 ? downMove : 0;
            double tr = trueRange(current, previous.close());
            plusDmSum += plusDm;
            minusDmSum += minusDm;
            trSum += tr;
            if (i >= period) {
                int oldIndex = i - period + 1;
                if (oldIndex > 1) {
                    CandleDto old = candles.get(oldIndex);
                    CandleDto oldPrevious = candles.get(oldIndex - 1);
                    if (old.high() != null && old.low() != null && oldPrevious.high() != null && oldPrevious.low() != null) {
                        double oldUp = old.high() - oldPrevious.high();
                        double oldDown = oldPrevious.low() - old.low();
                        plusDmSum -= oldUp > oldDown && oldUp > 0 ? oldUp : 0;
                        minusDmSum -= oldDown > oldUp && oldDown > 0 ? oldDown : 0;
                        trSum -= trueRange(old, oldPrevious.close());
                    }
                }
                double plusDi = trSum == 0 ? 0 : 100 * plusDmSum / trSum;
                double minusDi = trSum == 0 ? 0 : 100 * minusDmSum / trSum;
                double denominator = plusDi + minusDi;
                if (denominator > 0) {
                    dxValues.add(100 * Math.abs(plusDi - minusDi) / denominator);
                }
            }
        }
        if (dxValues.size() < period) {
            return insufficient(definition);
        }
        double adx = average(dxValues.subList(Math.max(0, dxValues.size() - period), dxValues.size()));
        double close = candles.get(candles.size() - 1).close();
        double previous = candles.get(candles.size() - period).close();
        double direction = close >= previous ? 1 : -1;
        double score = adx < 18 ? 0 : clamp(direction * (adx - 18) / 35, -1, 1);
        return signal(definition, adx, score, "ADX로 추세 강도를 확인하고 가격 방향을 결합했습니다.");
    }

    private IndicatorSignal obv(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int lookback = intParam(params, "lookback", 14);
        if (candles.size() < lookback + 2) {
            return insufficient(definition);
        }
        List<Double> obv = new ArrayList<>();
        double current = 0;
        obv.add(current);
        for (int i = 1; i < candles.size(); i++) {
            long volume = Optional.ofNullable(candles.get(i).volume()).orElse(0L);
            double close = candles.get(i).close();
            double previous = candles.get(i - 1).close();
            if (close > previous) {
                current += volume;
            } else if (close < previous) {
                current -= volume;
            }
            obv.add(current);
        }
        double last = obv.get(obv.size() - 1);
        double previous = obv.get(obv.size() - 1 - lookback);
        double averageVolume = candles.subList(candles.size() - lookback, candles.size()).stream()
                .map(CandleDto::volume)
                .filter(v -> v != null)
                .mapToDouble(Long::doubleValue)
                .average()
                .orElse(1);
        double score = clamp((last - previous) / Math.max(averageVolume * lookback, 1), -1, 1);
        return signal(definition, score, score, "OBV 누적 거래량 흐름으로 수급 방향을 평가했습니다.");
    }

    private IndicatorSignal momentum(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 10);
        List<Double> closes = closes(candles);
        if (closes.size() <= period) {
            return insufficient(definition);
        }
        double latest = closes.get(closes.size() - 1);
        double previous = closes.get(closes.size() - 1 - period);
        double momentum = (latest - previous) / previous;
        double score = clamp(momentum * 8, -1, 1);
        return signal(definition, momentum * 100, score, "지정 기간 가격 변화율로 순수 모멘텀을 평가했습니다.");
    }

    private IndicatorSignal rocSignal(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 12);
        Double value = roc(closes(candles), period);
        if (value == null) {
            return insufficient(definition);
        }
        double score = clamp(value * 7, -1, 1);
        return signal(definition, value * 100, score, "ROC로 가격 변화 속도를 평가했습니다.");
    }

    private IndicatorSignal cci(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 20);
        if (candles.size() < period) {
            return insufficient(definition);
        }
        List<Double> typicalPrices = candles.stream()
                .filter(c -> c.high() != null && c.low() != null && c.close() != null)
                .map(c -> (c.high() + c.low() + c.close()) / 3)
                .toList();
        if (typicalPrices.size() < period) {
            return insufficient(definition);
        }
        List<Double> window = typicalPrices.subList(typicalPrices.size() - period, typicalPrices.size());
        double mean = average(window);
        double meanDeviation = window.stream().mapToDouble(value -> Math.abs(value - mean)).average().orElse(0);
        if (meanDeviation == 0) {
            return insufficient(definition);
        }
        double cci = (window.get(window.size() - 1) - mean) / (0.015 * meanDeviation);
        double score;
        if (cci < -100) {
            score = clamp(Math.abs(cci + 100) / 180 + 0.25, 0, 1);
        } else if (cci > 100) {
            score = -clamp(Math.abs(cci - 100) / 180 + 0.25, 0, 1);
        } else {
            score = clamp(-cci / 300, -0.3, 0.3);
        }
        return signal(definition, cci, score, "CCI로 평균 대비 이탈 정도를 평가했습니다.");
    }

    private IndicatorSignal williamsR(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        if (candles.size() < period) {
            return insufficient(definition);
        }
        List<CandleDto> window = candles.subList(candles.size() - period, candles.size());
        double high = window.stream().map(CandleDto::high).filter(v -> v != null).mapToDouble(Double::doubleValue).max().orElse(Double.NaN);
        double low = window.stream().map(CandleDto::low).filter(v -> v != null).mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
        double close = candles.get(candles.size() - 1).close();
        if (Double.isNaN(high) || Double.isNaN(low) || high == low) {
            return insufficient(definition);
        }
        double value = ((high - close) / (high - low)) * -100;
        double score;
        if (value < -80) {
            score = clamp((-80 - value) / 20 + 0.2, 0, 1);
        } else if (value > -20) {
            score = -clamp((value + 20) / 20 + 0.2, 0, 1);
        } else {
            score = clamp((-50 - value) / 90, -0.25, 0.25);
        }
        return signal(definition, value, score, "Williams %R로 단기 가격 위치를 평가했습니다.");
    }

    private IndicatorSignal mfi(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 14);
        if (candles.size() < period + 1) {
            return insufficient(definition);
        }
        double positive = 0;
        double negative = 0;
        for (int i = candles.size() - period; i < candles.size(); i++) {
            CandleDto current = candles.get(i);
            CandleDto previous = candles.get(i - 1);
            if (current.high() == null || current.low() == null || previous.high() == null || previous.low() == null) {
                continue;
            }
            double typical = (current.high() + current.low() + current.close()) / 3;
            double previousTypical = (previous.high() + previous.low() + previous.close()) / 3;
            double flow = typical * Optional.ofNullable(current.volume()).orElse(0L);
            if (typical > previousTypical) {
                positive += flow;
            } else if (typical < previousTypical) {
                negative += flow;
            }
        }
        if (positive + negative == 0) {
            return insufficient(definition);
        }
        double value = negative == 0 ? 100 : 100 - (100 / (1 + positive / negative));
        double score;
        if (value < 20) {
            score = clamp((20 - value) / 20 + 0.2, 0, 1);
        } else if (value > 80) {
            score = -clamp((value - 80) / 20 + 0.2, 0, 1);
        } else {
            score = clamp((50 - value) / 90, -0.25, 0.25);
        }
        return signal(definition, value, score, "MFI로 가격과 거래량을 함께 반영한 과열도를 평가했습니다.");
    }

    private IndicatorSignal vwapDeviation(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 30);
        if (candles.size() < period) {
            return insufficient(definition);
        }
        List<CandleDto> window = candles.subList(candles.size() - period, candles.size());
        double money = 0;
        double volume = 0;
        for (CandleDto candle : window) {
            if (candle.high() == null || candle.low() == null || candle.volume() == null) {
                continue;
            }
            double typical = (candle.high() + candle.low() + candle.close()) / 3;
            money += typical * candle.volume();
            volume += candle.volume();
        }
        if (volume == 0) {
            return insufficient(definition);
        }
        double vwap = money / volume;
        double close = candles.get(candles.size() - 1).close();
        double deviation = (close - vwap) / vwap;
        double score = clamp(-deviation * 10, -1, 1);
        return signal(definition, deviation * 100, score, "VWAP 대비 가격 이격을 평균회귀 관점으로 평가했습니다.");
    }

    private IndicatorSignal donchian(List<CandleDto> candles, IndicatorDefinition definition, Map<String, Object> params) {
        int period = intParam(params, "period", 20);
        if (candles.size() < period + 1) {
            return insufficient(definition);
        }
        List<CandleDto> previousWindow = candles.subList(candles.size() - period - 1, candles.size() - 1);
        double high = previousWindow.stream().map(CandleDto::high).filter(v -> v != null).mapToDouble(Double::doubleValue).max().orElse(Double.NaN);
        double low = previousWindow.stream().map(CandleDto::low).filter(v -> v != null).mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
        double close = candles.get(candles.size() - 1).close();
        if (Double.isNaN(high) || Double.isNaN(low) || high == low) {
            return insufficient(definition);
        }
        double position = (close - low) / (high - low);
        double score = position > 1 ? 0.9 : position < 0 ? -0.9 : clamp((position - 0.5) * 1.4, -0.6, 0.6);
        return signal(definition, position, score, "Donchian 채널 돌파와 채널 내 위치를 추세 관점으로 평가했습니다.");
    }

    private List<Double> adaptiveReturnSamples(List<Double> closes, int lookback, int confirmationLookback) {
        int maxHorizon = Math.min(Math.max(1, lookback), closes.size() - 1);
        List<Integer> horizons = new ArrayList<>();
        addHorizon(horizons, 1, maxHorizon);
        addHorizon(horizons, confirmationLookback, maxHorizon);
        addHorizon(horizons, Math.max(1, maxHorizon / 2), maxHorizon);
        addHorizon(horizons, maxHorizon, maxHorizon);

        List<Double> samples = new ArrayList<>();
        for (int horizon : horizons) {
            for (int i = horizon; i < closes.size(); i++) {
                Double value = percentMove(closes.get(i), closes.get(i - horizon));
                if (finite(value)) {
                    samples.add(Math.abs(value));
                }
            }
        }
        return samples;
    }

    private void addHorizon(List<Integer> horizons, int horizon, int maxHorizon) {
        int bounded = Math.max(1, Math.min(horizon, maxHorizon));
        if (!horizons.contains(bounded)) {
            horizons.add(bounded);
        }
    }

    private Double returnFrom(List<Double> closes, int horizon) {
        if (horizon <= 0 || closes.size() <= horizon) {
            return null;
        }
        return percentMove(closes.get(closes.size() - 1), closes.get(closes.size() - 1 - horizon));
    }

    private Double percentMove(Double latest, Double previous) {
        if (!finite(latest) || !finite(previous) || previous == 0) {
            return null;
        }
        return (latest - previous) / previous;
    }

    private Double strongestMove(Double... moves) {
        Double strongest = null;
        for (Double move : moves) {
            if (!finite(move)) {
                continue;
            }
            if (strongest == null || Math.abs(move) > Math.abs(strongest)) {
                strongest = move;
            }
        }
        return strongest;
    }

    private RobustStats robustStats(List<Double> values) {
        List<Double> cleaned = values.stream()
                .filter(value -> finite(value) && value >= 0)
                .sorted()
                .toList();
        if (cleaned.isEmpty()) {
            return new RobustStats(0, 0.000000001, 0);
        }
        double median = median(cleaned);
        List<Double> deviations = cleaned.stream()
                .map(value -> Math.abs(value - median))
                .sorted()
                .toList();
        double medianDeviation = median(deviations);
        double scale = Math.max(medianDeviation * 1.4826, median * 0.5);
        return new RobustStats(median, Math.max(scale, 0.000000001), cleaned.size());
    }

    private double median(List<Double> sortedValues) {
        int size = sortedValues.size();
        if (size == 0) {
            return 0;
        }
        int middle = size / 2;
        if (size % 2 == 1) {
            return sortedValues.get(middle);
        }
        return (sortedValues.get(middle - 1) + sortedValues.get(middle)) / 2.0;
    }

    private double adaptiveMagnitudeScore(double magnitude, RobustStats stats, double sensitivity) {
        if (!finite(magnitude) || magnitude <= 0 || stats.count() == 0) {
            return 0;
        }
        double surprise = (magnitude - stats.median()) / stats.scale();
        if (surprise <= 0) {
            return 0;
        }
        return clamp(surprise / (surprise + sensitivity), 0, 1);
    }

    private double adaptiveVolumeScore(List<CandleDto> candles, int lookback, double sensitivity) {
        if (candles.size() < 3) {
            return 0;
        }
        Long latestVolume = candles.get(candles.size() - 1).volume();
        if (latestVolume == null || latestVolume <= 0) {
            return 0;
        }
        int start = Math.max(0, candles.size() - 1 - lookback);
        List<Double> volumes = candles.subList(start, candles.size() - 1).stream()
                .map(CandleDto::volume)
                .filter(value -> value != null && value > 0)
                .map(Long::doubleValue)
                .toList();
        RobustStats stats = robustStats(volumes);
        return adaptiveMagnitudeScore(latestVolume.doubleValue(), stats, sensitivity);
    }

    private double adaptiveBreakoutScore(
            List<CandleDto> candles,
            int lookback,
            int direction,
            RobustStats moveStats,
            double sensitivity
    ) {
        if (candles.size() < 3) {
            return 0;
        }
        CandleDto latest = candles.get(candles.size() - 1);
        if (!finite(latest.close())) {
            return 0;
        }
        int start = Math.max(0, candles.size() - 1 - lookback);
        List<CandleDto> window = candles.subList(start, candles.size() - 1);
        if (window.isEmpty()) {
            return 0;
        }
        double close = latest.close();
        if (direction > 0) {
            double previousHigh = window.stream()
                    .map(CandleDto::high)
                    .filter(value -> finite(value))
                    .mapToDouble(Double::doubleValue)
                    .max()
                    .orElse(close);
            if (close <= previousHigh) {
                return 0;
            }
            return adaptiveMagnitudeScore((close - previousHigh) / close, moveStats, sensitivity);
        }
        double previousLow = window.stream()
                .map(CandleDto::low)
                .filter(value -> finite(value))
                .mapToDouble(Double::doubleValue)
                .min()
                .orElse(close);
        if (close >= previousLow || previousLow == 0) {
            return 0;
        }
        return adaptiveMagnitudeScore((previousLow - close) / previousLow, moveStats, sensitivity);
    }

    private double continuationScore(Double confirmationMove, int direction, RobustStats moveStats, double sensitivity) {
        if (!finite(confirmationMove) || Math.signum(confirmationMove) != direction) {
            return 0;
        }
        return adaptiveMagnitudeScore(Math.abs(confirmationMove), moveStats, sensitivity);
    }

    private boolean isOpposite(Double move, int direction) {
        return finite(move) && Math.signum(move) == -direction;
    }

    private boolean isSessionDominant(Double effectiveMove, Double sessionMove) {
        return finite(effectiveMove) && finite(sessionMove) && Math.abs(effectiveMove - sessionMove) < 0.0000000001;
    }

    private Map<String, Object> mergedParams(String defaultParamsJson, String paramsJson) {
        Map<String, Object> merged = new HashMap<>();
        readMap(defaultParamsJson).forEach(merged::put);
        readMap(paramsJson).forEach(merged::put);
        return merged;
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private int intParam(Map<String, Object> params, String key, int fallback) {
        Object value = params.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Integer.parseInt(text);
        }
        return fallback;
    }

    private double doubleParam(Map<String, Object> params, String key, double fallback) {
        Object value = params.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Double.parseDouble(text);
        }
        return fallback;
    }

    private List<Double> closes(List<CandleDto> candles) {
        return candles.stream().map(CandleDto::close).toList();
    }

    private Double calculateRsi(List<Double> closes, int period) {
        if (closes.size() <= period) {
            return null;
        }
        double gain = 0;
        double loss = 0;
        int start = closes.size() - period;
        for (int i = start; i < closes.size(); i++) {
            double change = closes.get(i) - closes.get(i - 1);
            if (change >= 0) {
                gain += change;
            } else {
                loss -= change;
            }
        }
        if (gain + loss == 0) {
            return 50.0;
        }
        if (loss == 0) {
            return 100.0;
        }
        double rs = gain / loss;
        return 100 - (100 / (1 + rs));
    }

    private Double sma(List<Double> values, int period) {
        if (values.size() < period) {
            return null;
        }
        return average(values.subList(values.size() - period, values.size()));
    }

    private Double lastEma(List<Double> values, int period) {
        return last(emaSeries(values, period));
    }

    private List<Double> emaSeries(List<Double> values, int period) {
        List<Double> result = new ArrayList<>();
        if (values.isEmpty() || period <= 0) {
            return result;
        }
        double multiplier = 2.0 / (period + 1);
        Double ema = null;
        for (int i = 0; i < values.size(); i++) {
            double value = values.get(i);
            if (i + 1 < period) {
                result.add(null);
                continue;
            }
            if (ema == null) {
                ema = average(values.subList(i + 1 - period, i + 1));
            } else {
                ema = ((value - ema) * multiplier) + ema;
            }
            result.add(ema);
        }
        return result;
    }

    private Double roc(List<Double> closes, int period) {
        if (closes.size() <= period) {
            return null;
        }
        double latest = closes.get(closes.size() - 1);
        double previous = closes.get(closes.size() - 1 - period);
        if (previous == 0) {
            return null;
        }
        return (latest - previous) / previous;
    }

    private Double atr(List<CandleDto> candles, int period) {
        if (candles.size() <= period) {
            return null;
        }
        List<Double> ranges = new ArrayList<>();
        int start = candles.size() - period;
        for (int i = start; i < candles.size(); i++) {
            ranges.add(trueRange(candles.get(i), candles.get(i - 1).close()));
        }
        return average(ranges);
    }

    private double trueRange(CandleDto candle, double previousClose) {
        if (candle.high() == null || candle.low() == null) {
            return Math.abs(candle.close() - previousClose);
        }
        double highLow = candle.high() - candle.low();
        double highClose = Math.abs(candle.high() - previousClose);
        double lowClose = Math.abs(candle.low() - previousClose);
        return Math.max(highLow, Math.max(highClose, lowClose));
    }

    private Double last(List<Double> values) {
        for (int i = values.size() - 1; i >= 0; i--) {
            Double value = values.get(i);
            if (value != null && !value.isNaN() && !value.isInfinite()) {
                return value;
            }
        }
        return null;
    }

    private double average(List<Double> values) {
        OptionalDouble average = values.stream().filter(value -> value != null && !value.isNaN()).mapToDouble(Double::doubleValue).average();
        return average.orElse(0);
    }

    private double standardDeviation(List<Double> values, double mean) {
        return Math.sqrt(values.stream().mapToDouble(value -> Math.pow(value - mean, 2)).average().orElse(0));
    }

    private IndicatorSignal signal(IndicatorDefinition definition, Double value, double score, String explanation) {
        double roundedScore = round(clamp(score, -1, 1));
        double confidence = round(clamp(Math.abs(roundedScore) + 0.15, 0.15, 0.95));
        return new IndicatorSignal(
                definition.getCode(),
                definition.getName(),
                recommendationText(roundedScore),
                value == null ? null : round(value),
                roundedScore,
                confidence,
                explanation
        );
    }

    private IndicatorSignal neutral(IndicatorDefinition definition, String explanation) {
        return new IndicatorSignal(definition.getCode(), definition.getName(), "중립", null, 0, 0.1, explanation);
    }

    private IndicatorSignal insufficient(IndicatorDefinition definition) {
        return neutral(definition, "이 지표를 계산하기에 충분한 과거 데이터가 아직 없습니다.");
    }

    private String recommendationText(double score) {
        RecommendationThresholds thresholds = thresholdContext.get();
        return (thresholds == null ? thresholdService.current() : thresholds).recommendationText(score);
    }

    private String summary(RecommendationThresholds thresholds, double score, double confidence, int bullish, int bearish, int total) {
        String action = thresholds.recommendationText(score);
        return "%s 의견입니다. 종합 점수는 %s, 신뢰도는 %s%%이며 상승 신호 %d개, 하락 신호 %d개, 전체 지표 %d개를 반영했습니다."
                .formatted(action, format(score), format(confidence * 100), bullish, bearish, total);
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean finite(Double value) {
        return value != null && !value.isNaN() && !value.isInfinite();
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private String format(double value) {
        return String.format(Locale.KOREA, "%.2f", value);
    }

    private record RobustStats(double median, double scale, int count) {
    }

    private record MarketContext(Double sessionChangePercent) {
        static MarketContext empty() {
            return new MarketContext(null);
        }

        static MarketContext from(MarketSeries series) {
            Double percent = series.regularMarketChangePercent();
            if (!finite(percent)) {
                BigDecimal price = series.regularMarketPrice();
                BigDecimal previousClose = series.previousClose();
                if (price != null && previousClose != null && previousClose.compareTo(BigDecimal.ZERO) > 0) {
                    percent = price.subtract(previousClose)
                            .divide(previousClose, 8, java.math.RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .doubleValue();
                }
            }
            return new MarketContext(finite(percent) ? percent : null);
        }

        Double sessionReturn() {
            return sessionChangePercent == null ? null : sessionChangePercent / 100.0;
        }
    }
}
