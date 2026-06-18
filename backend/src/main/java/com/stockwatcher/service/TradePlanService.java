package com.stockwatcher.service;

import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.TradePlanDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class TradePlanService {
    private final RecommendationThresholdService thresholdService;

    public TradePlanService(RecommendationThresholdService thresholdService) {
        this.thresholdService = thresholdService;
    }

    public TradePlanDto build(BigDecimal currentPrice, List<CandleDto> candles, RecommendationResult result) {
        if (currentPrice == null || candles == null || candles.size() < 20) {
            return new TradePlanDto(
                    "WAIT",
                    "관망",
                    "데이터 부족",
                    "충분한 캔들이 쌓인 뒤 판단하세요.",
                    "보유 중이라면 임의 매도보다 추가 데이터 확인이 우선입니다.",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "분석 데이터가 부족하면 매매 계획이 무효입니다.",
                    "캔들 수가 부족해 가격대 신뢰도가 낮습니다.",
                    List.of("분석 가능한 과거 데이터가 충분하지 않습니다.")
            );
        }

        List<CandleDto> sorted = candles.stream()
                .filter(candle -> candle.close() != null)
                .sorted(Comparator.comparing(CandleDto::time))
                .toList();
        double price = currentPrice.doubleValue();
        double atr = Math.max(atr(sorted, 14), price * 0.01);
        double buffer = Math.max(atr * 0.35, price * 0.003);
        int lookback = Math.min(60, sorted.size());
        List<CandleDto> window = sorted.subList(sorted.size() - lookback, sorted.size());
        double support = low(window);
        double resistance = high(window);
        double recentLow = low(sorted.subList(sorted.size() - Math.min(20, sorted.size()), sorted.size()));
        double recentHigh = high(sorted.subList(sorted.size() - Math.min(20, sorted.size()), sorted.size()));

        double score = result.signalScore();
        double confidence = result.confidence();
        RecommendationThresholds thresholds = thresholdService.current();
        String action = thresholds.nowAction(score, confidence);
        String label = thresholds.actionLabel(action);
        String bias = thresholds.marketBias(score);

        Double entryFrom;
        Double entryTo;
        Double stopLoss;
        Double takeProfit1;
        Double takeProfit2;
        Double trailingStop;
        String buyTiming;
        String sellTiming;
        String invalidation;

        if ("BUY_NOW".equals(action)) {
            entryFrom = price - atr * 0.35;
            entryTo = price + atr * 0.15;
            stopLoss = Math.min(price - atr * 1.25, support - buffer);
            double risk = Math.max(entryTo - stopLoss, atr);
            takeProfit1 = Math.max(price + risk * 1.25, nearestUpperTarget(price, recentHigh, resistance, atr));
            takeProfit2 = Math.max(price + risk * 1.9, resistance + atr * 0.6);
            trailingStop = Math.max(price - atr, recentLow - buffer);
            buyTiming = "현재가가 진입 구간 안에 있으면 분할 매수 우위입니다.";
            sellTiming = "1차 목표가에서 일부 이익 실현, 추세가 꺾이거나 트레일링 스톱 이탈 시 잔여 물량 청산입니다.";
            invalidation = "종가가 손절가 아래로 마감하면 매수 시나리오를 폐기합니다.";
        } else if ("BUY_ON_PULLBACK".equals(action)) {
            entryFrom = Math.max(support, price - atr * 0.9);
            entryTo = price - atr * 0.2;
            stopLoss = Math.min(entryFrom - atr * 0.75, support - buffer);
            double risk = Math.max(entryTo - stopLoss, atr);
            takeProfit1 = Math.max(price + risk, nearestUpperTarget(price, recentHigh, resistance, atr));
            takeProfit2 = Math.max(price + risk * 1.7, resistance + atr * 0.35);
            trailingStop = Math.max(entryFrom - atr * 0.25, recentLow - buffer);
            buyTiming = "지금 추격보다 진입 구간까지 눌림이 오거나, 직전 고점 돌파 후 재확인될 때 매수 우위입니다.";
            sellTiming = "목표가 도달 전이라도 종합 점수가 중립 아래로 떨어지면 비중을 줄입니다.";
            invalidation = "진입 전 손절가 아래로 내려가거나 하락 신호가 확대되면 대기합니다.";
        } else if ("BUY_WATCH".equals(action)) {
            entryFrom = Math.max(support, price - atr * 1.05);
            entryTo = Math.min(price - atr * 0.25, support + atr * 0.85);
            if (entryTo < entryFrom) {
                entryTo = entryFrom + atr * 0.45;
            }
            stopLoss = entryFrom - atr * 0.85;
            takeProfit1 = Math.max(recentHigh, price + atr * 1.05);
            takeProfit2 = Math.max(resistance, price + atr * 1.65);
            trailingStop = price - atr * 0.9;
            buyTiming = "매수 후보로 유지하되 즉시 진입보다 눌림, 거래량 회복, 점수 상향 돌파를 확인합니다.";
            sellTiming = "보유 중이면 유지 가능하지만, 점수가 " + format(thresholds.sell()) + " 이하로 내려가면 비중 축소를 검토합니다.";
            invalidation = "매수 관심 점수 아래로 약해지거나 지지 구간을 이탈하면 관심 신호를 해제합니다.";
        } else if ("SELL_OR_AVOID".equals(action)) {
            entryFrom = null;
            entryTo = null;
            stopLoss = price + atr * 0.8;
            takeProfit1 = Math.max(support, price - atr * 1.1);
            takeProfit2 = Math.max(support - atr * 0.7, price - atr * 1.8);
            trailingStop = price + atr * 0.5;
            buyTiming = "신규 매수는 피하고, 종가가 저항선을 회복하며 점수가 중립 이상으로 돌아설 때 재검토합니다.";
            sellTiming = "보유 중이라면 현재가 부근에서 일부 매도하거나 반등 시 비중 축소가 우선입니다.";
            invalidation = "종가가 재진입 기준을 회복하고 매수 신호가 늘어나면 매도 관점을 재평가합니다.";
        } else if ("SELL_WATCH".equals(action)) {
            entryFrom = null;
            entryTo = null;
            stopLoss = price + atr * 0.9;
            takeProfit1 = Math.max(support, price - atr * 0.9);
            takeProfit2 = Math.max(support - atr * 0.45, price - atr * 1.45);
            trailingStop = price + atr * 0.55;
            buyTiming = "신규 매수는 보류하고 하락 신호가 줄어드는지 확인합니다.";
            sellTiming = "보유 중이면 손절가와 비중을 먼저 점검하고, 매도 기준 이탈 시 축소합니다.";
            invalidation = "점수가 중립 구간으로 회복되고 단기 저항을 돌파하면 매도 주의를 해제합니다.";
        } else if ("SELL_NOW".equals(action)) {
            entryFrom = null;
            entryTo = null;
            stopLoss = price + atr * 0.55;
            takeProfit1 = Math.max(support, price - atr * 1.3);
            takeProfit2 = Math.max(support - atr, price - atr * 2.1);
            trailingStop = price + atr * 0.35;
            buyTiming = "신규 매수 구간이 아닙니다. 강한 하락 신호가 완화될 때까지 대기하세요.";
            sellTiming = "보유 중이면 지금 매도 또는 즉시 비중 축소가 우선입니다.";
            invalidation = "강한 매도 점수가 해소되고 현재가가 단기 저항 위에서 지지되면 매도 관점을 폐기합니다.";
        } else {
            entryFrom = Math.max(support, recentLow - buffer);
            entryTo = Math.min(price - atr * 0.15, support + atr * 0.7);
            if (entryTo < entryFrom) {
                entryTo = entryFrom + atr * 0.5;
            }
            stopLoss = entryFrom - atr * 0.9;
            takeProfit1 = Math.max(recentHigh, price + atr * 1.1);
            takeProfit2 = Math.max(resistance, price + atr * 1.8);
            trailingStop = price - atr;
            buyTiming = "지금은 즉시 매수보다 대기입니다. 지지 구간까지 눌리거나 저항 돌파 후 신호가 강화되면 진입합니다.";
            sellTiming = "보유 중이라면 손절가 이탈 또는 종합 점수 " + format(thresholds.sell()) + " 이하 전환 시 매도합니다.";
            invalidation = "지지 구간 이탈 또는 신호 방향 전환 시 매수 대기를 취소합니다.";
        }

        double risk = entryTo == null || stopLoss == null
                ? Math.abs(price - nullToValue(trailingStop, price))
                : Math.max(Math.abs(entryTo - stopLoss), atr * 0.25);
        if (takeProfit1 != null && takeProfit2 != null && takeProfit2 <= takeProfit1) {
            takeProfit2 = takeProfit1 + atr * 0.85;
        }
        double reward = Math.abs(takeProfit1 - price);
        double riskReward = risk == 0 ? null : round(reward / risk);

        return new TradePlanDto(
                action,
                label,
                bias,
                buyTiming,
                sellTiming,
                nullableRound(entryFrom),
                nullableRound(entryTo),
                nullableRound(stopLoss),
                nullableRound(takeProfit1),
                nullableRound(takeProfit2),
                nullableRound(trailingStop),
                riskReward,
                invalidation,
                "가격대는 최근 변동성(ATR)과 지지/저항을 반영한 기준이며, 갱신 주기마다 재계산됩니다.",
                reasons(result, support, resistance, atr)
        );
    }

    private List<String> reasons(RecommendationResult result, double support, double resistance, double atr) {
        List<String> reasons = new ArrayList<>();
        reasons.add("종합 점수 " + format(result.signalScore()) + ", 신뢰도 " + format(result.confidence() * 100) + "%");
        reasons.add("최근 지지 " + format(support) + ", 저항 " + format(resistance) + ", ATR " + format(atr));
        result.indicators().stream()
                .sorted(Comparator.comparingDouble(signal -> -Math.abs(signal.score())))
                .limit(3)
                .forEach(signal -> reasons.add(signal.name() + " " + signal.recommendation() + " (" + format(signal.score()) + ")"));
        return reasons;
    }

    private double nearestUpperTarget(double price, double recentHigh, double resistance, double atr) {
        double target = Math.min(recentHigh > price ? recentHigh : price + atr * 1.2, resistance > price ? resistance : price + atr * 1.8);
        return Math.max(target, price + atr);
    }

    private double atr(List<CandleDto> candles, int period) {
        if (candles.size() <= period) {
            return 0;
        }
        int start = candles.size() - period;
        double sum = 0;
        int count = 0;
        for (int i = start; i < candles.size(); i++) {
            CandleDto current = candles.get(i);
            CandleDto previous = candles.get(i - 1);
            if (current.high() == null || current.low() == null || previous.close() == null) {
                continue;
            }
            double highLow = current.high() - current.low();
            double highClose = Math.abs(current.high() - previous.close());
            double lowClose = Math.abs(current.low() - previous.close());
            sum += Math.max(highLow, Math.max(highClose, lowClose));
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }

    private double high(List<CandleDto> candles) {
        return candles.stream()
                .map(CandleDto::high)
                .filter(value -> value != null && !value.isNaN())
                .mapToDouble(Double::doubleValue)
                .max()
                .orElse(candles.get(candles.size() - 1).close());
    }

    private double low(List<CandleDto> candles) {
        return candles.stream()
                .map(CandleDto::low)
                .filter(value -> value != null && !value.isNaN())
                .mapToDouble(Double::doubleValue)
                .min()
                .orElse(candles.get(candles.size() - 1).close());
    }

    private Double nullableRound(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return null;
        }
        return round(value);
    }

    private double nullToValue(Double value, double fallback) {
        return value == null ? fallback : value;
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private String format(double value) {
        return String.format("%.2f", value);
    }
}
