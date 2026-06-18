package com.stockwatcher.service;

import com.stockwatcher.dto.AssetPositionResponse;
import com.stockwatcher.dto.RebalanceItemDto;
import com.stockwatcher.dto.RebalanceProposalDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RebalanceService {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final AssetPositionService assetPositionService;
    private final SystemSettingService settings;

    public RebalanceService(AssetPositionService assetPositionService, SystemSettingService settings) {
        this.assetPositionService = assetPositionService;
        this.settings = settings;
    }

    public RebalanceProposalDto proposal() {
        List<AssetPositionResponse> positions = assetPositionService.list().stream()
                .filter(AssetPositionResponse::hasPosition)
                .toList();
        BigDecimal cash = moneySetting("portfolio.availableCash", BigDecimal.ZERO);
        BigDecimal marketValue = positions.stream()
                .map(AssetPositionResponse::marketValue)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal portfolioValue = marketValue.add(cash);
        if (positions.isEmpty() || portfolioValue.compareTo(BigDecimal.ZERO) <= 0) {
            return new RebalanceProposalDto(
                    scale(portfolioValue),
                    scale(cash),
                    0.0,
                    List.of(),
                    List.of("보유 자산과 현금 설정을 입력하면 리밸런싱 제안이 계산됩니다."),
                    Instant.now()
            );
        }

        Map<Long, Double> targets = targetWeights(positions);
        BigDecimal minTrade = moneySetting("rebalance.minTradeAmount", BigDecimal.ZERO);
        List<RebalanceItemDto> items = new ArrayList<>();
        double totalDrift = 0;
        for (AssetPositionResponse position : positions) {
            BigDecimal currentValue = defaultZero(position.marketValue());
            double currentWeight = currentValue.multiply(ONE_HUNDRED)
                    .divide(portfolioValue, 6, RoundingMode.HALF_UP)
                    .doubleValue();
            double targetWeight = targets.getOrDefault(position.targetId(), 0.0);
            BigDecimal targetValue = portfolioValue
                    .multiply(BigDecimal.valueOf(targetWeight))
                    .divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP);
            BigDecimal tradeAmount = targetValue.subtract(currentValue).setScale(4, RoundingMode.HALF_UP);
            String action = action(tradeAmount, minTrade);
            totalDrift += Math.abs(targetWeight - currentWeight);
            items.add(new RebalanceItemDto(
                    position.targetId(),
                    position.symbol(),
                    scale(currentValue),
                    round(currentWeight),
                    round(targetWeight),
                    scale(targetValue),
                    scale(tradeAmount),
                    action,
                    reason(position, action, targetWeight, currentWeight)
            ));
        }

        return new RebalanceProposalDto(
                scale(portfolioValue),
                scale(cash),
                round(totalDrift / 2.0),
                items.stream()
                        .sorted((left, right) -> right.tradeAmount().abs().compareTo(left.tradeAmount().abs()))
                        .toList(),
                notes(positions, cash, totalDrift),
                Instant.now()
        );
    }

    private Map<Long, Double> targetWeights(List<AssetPositionResponse> positions) {
        double maxSingle = doubleSetting("rebalance.maxSinglePositionPercent", 35.0, 1.0, 100.0);
        double manualSum = positions.stream()
                .map(AssetPositionResponse::targetWeightPercent)
                .filter(value -> value != null && value > 0)
                .mapToDouble(Double::doubleValue)
                .sum();
        double remaining = Math.max(0, 100.0 - manualSum);
        double autoBasisSum = positions.stream()
                .filter(position -> position.targetWeightPercent() == null || position.targetWeightPercent() <= 0)
                .mapToDouble(this::dynamicBasis)
                .sum();

        Map<Long, Double> raw = new LinkedHashMap<>();
        for (AssetPositionResponse position : positions) {
            Double manual = position.targetWeightPercent();
            double target = manual != null && manual > 0
                    ? manual
                    : autoBasisSum <= 0 ? 0 : remaining * dynamicBasis(position) / autoBasisSum;
            raw.put(position.targetId(), Math.min(maxSingle, target));
        }
        return raw;
    }

    private double dynamicBasis(AssetPositionResponse position) {
        double basis = 1.0;
        String signal = position.managementSignal() == null ? "" : position.managementSignal();
        if (signal.contains("비중 축소") || signal.contains("손절")) {
            basis *= 0.55;
        } else if (signal.contains("추가매수") || signal.contains("보유 유지")) {
            basis *= 1.15;
        }
        if ("높음".equals(position.positionStatus())) {
            basis *= 0.65;
        } else if ("낮음".equals(position.positionStatus())) {
            basis *= 1.05;
        }
        if (position.unrealizedProfitPercent() != null && position.unrealizedProfitPercent() <= -8) {
            basis *= 0.75;
        }
        return Math.max(0.1, basis);
    }

    private String action(BigDecimal tradeAmount, BigDecimal minTrade) {
        if (tradeAmount.abs().compareTo(minTrade) < 0) {
            return "HOLD";
        }
        return tradeAmount.compareTo(BigDecimal.ZERO) > 0 ? "BUY" : "SELL";
    }

    private String reason(AssetPositionResponse position, String action, double targetWeight, double currentWeight) {
        String drift = "현재 %.1f%% → 목표 %.1f%%".formatted(currentWeight, targetWeight);
        return switch (action) {
            case "BUY" -> drift + ". 신호와 목표 비중 대비 부족분을 분할 매수 후보로 봅니다.";
            case "SELL" -> drift + ". 목표 비중 대비 초과분을 줄여 리스크를 낮춥니다.";
            default -> drift + ". 최소 거래 금액 미만이라 유지가 우선입니다.";
        };
    }

    private List<String> notes(List<AssetPositionResponse> positions, BigDecimal cash, double totalDrift) {
        List<String> notes = new ArrayList<>();
        notes.add("현금 설정 " + scale(cash).stripTrailingZeros().toPlainString() + "을 포함해 계산했습니다.");
        if (totalDrift >= 20) {
            notes.add("비중 이탈이 큽니다. 한 번에 맞추기보다 여러 번 나눠 조정하는 편이 안전합니다.");
        }
        long highRisk = positions.stream().filter(position -> "높음".equals(position.positionStatus())).count();
        if (highRisk > 0) {
            notes.add("위험도가 높은 보유 종목 " + highRisk + "개는 추가매수보다 손절/비중 축소 기준 확인이 우선입니다.");
        }
        return notes;
    }

    private BigDecimal moneySetting(String key, BigDecimal fallback) {
        try {
            return new BigDecimal(settings.value(key, fallback.toPlainString()).trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private double doubleSetting(String key, double fallback, double min, double max) {
        try {
            double parsed = Double.parseDouble(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, parsed));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    private Double round(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return null;
        }
        return Math.round(value * 10000.0) / 10000.0;
    }
}
