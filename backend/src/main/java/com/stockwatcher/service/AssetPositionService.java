package com.stockwatcher.service;

import com.stockwatcher.domain.AssetPosition;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.AssetPositionInsightDto;
import com.stockwatcher.dto.AssetPositionRequest;
import com.stockwatcher.dto.AssetPositionResponse;
import com.stockwatcher.dto.TradePlanDto;
import com.stockwatcher.repository.AssetPositionRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class AssetPositionService {
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final int MONEY_SCALE = 4;

    private final AssetPositionRepository assetPositionRepository;
    private final StockTargetService stockTargetService;
    private final RecommendationThresholdService thresholdService;
    private final CurrentUserService currentUserService;

    public AssetPositionService(
            AssetPositionRepository assetPositionRepository,
            StockTargetService stockTargetService,
            RecommendationThresholdService thresholdService,
            CurrentUserService currentUserService
    ) {
        this.assetPositionRepository = assetPositionRepository;
        this.stockTargetService = stockTargetService;
        this.thresholdService = thresholdService;
        this.currentUserService = currentUserService;
    }

    @Transactional
    public List<AssetPositionResponse> list() {
        return assetPositionRepository.findByStockTarget_Owner_IdAndActiveTrueOrderByStockTarget_SymbolAsc(currentUserService.requireUserId()).stream()
                .map(position -> response(position.getStockTarget(), position, position.getStockTarget().getLastPrice(), null, null))
                .toList();
    }

    @Transactional
    public AssetPositionResponse get(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        AssetPosition position = assetPositionRepository.findByStockTarget(target).orElse(null);
        return response(target, position, target.getLastPrice(), null, null);
    }

    @Transactional
    public AssetPositionResponse upsert(Long targetId, AssetPositionRequest request) {
        StockTarget target = stockTargetService.getEntity(targetId);
        AssetPosition position = assetPositionRepository.findByStockTarget(target)
                .orElseGet(() -> {
                    AssetPosition created = new AssetPosition();
                    created.setStockTarget(target);
                    return created;
                });
        position.setQuantity(defaultZero(request.quantity()));
        position.setAveragePrice(defaultZero(request.averagePrice()));
        position.setStopLossPrice(request.stopLossPrice());
        position.setTakeProfitPrice(request.takeProfitPrice());
        position.setAddBuyPrice(request.addBuyPrice());
        position.setMaxAdditionalBuyAmount(request.maxAdditionalBuyAmount());
        position.setTargetWeightPercent(request.targetWeightPercent());
        position.setRiskBudgetPercent(request.riskBudgetPercent());
        position.setTrailingStopPercent(request.trailingStopPercent());
        position.setActive(request.active() == null || request.active());
        position.setNote(blankToNull(request.note()));
        AssetPosition saved = assetPositionRepository.save(position);
        return response(target, saved, target.getLastPrice(), null, null);
    }

    @Transactional
    public void delete(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        assetPositionRepository.deleteByStockTarget(target);
    }

    public AssetPositionInsightDto insight(
            StockTarget target,
            BigDecimal currentPrice,
            TradePlanDto tradePlan,
            RecommendationResult result
    ) {
        AssetPosition position = assetPositionRepository.findByStockTarget(target).orElse(null);
        AssetPositionResponse summary = response(target, position, currentPrice, tradePlan, result);
        return new AssetPositionInsightDto(
                summary.hasPosition(),
                summary.quantity(),
                summary.averagePrice(),
                summary.investedAmount(),
                summary.marketValue(),
                summary.unrealizedProfitAmount(),
                summary.unrealizedProfitPercent(),
                summary.stopLossPrice(),
                summary.takeProfitPrice(),
                summary.addBuyPrice(),
                summary.managementSignal(),
                summary.positionStatus(),
                summary.managementSummary(),
                summary.actionItems()
        );
    }

    public AssetPositionResponse response(
            StockTarget target,
            AssetPosition position,
            BigDecimal currentPrice,
            TradePlanDto tradePlan,
            RecommendationResult result
    ) {
        boolean hasPosition = position != null && positive(position.getQuantity()) && positive(position.getAveragePrice()) && position.isActive();
        BigDecimal quantity = position == null ? BigDecimal.ZERO : defaultZero(position.getQuantity());
        BigDecimal averagePrice = position == null ? BigDecimal.ZERO : defaultZero(position.getAveragePrice());
        BigDecimal investedAmount = hasPosition ? scale(quantity.multiply(averagePrice)) : BigDecimal.ZERO;
        BigDecimal marketValue = hasPosition && currentPrice != null ? scale(quantity.multiply(currentPrice)) : BigDecimal.ZERO;
        BigDecimal unrealizedProfit = hasPosition && currentPrice != null ? scale(marketValue.subtract(investedAmount)) : BigDecimal.ZERO;
        Double unrealizedPercent = hasPosition && positive(investedAmount)
                ? percent(unrealizedProfit, investedAmount)
                : null;

        BigDecimal stopLossPrice = position == null ? null : position.getStopLossPrice();
        BigDecimal takeProfitPrice = position == null ? null : position.getTakeProfitPrice();
        BigDecimal addBuyPrice = position == null ? null : position.getAddBuyPrice();
        Double stopGap = gapPercent(currentPrice, stopLossPrice);
        Double takeProfitGap = gapPercent(currentPrice, takeProfitPrice);
        Double addBuyGap = gapPercent(currentPrice, addBuyPrice);

        Decision decision = decision(
                hasPosition,
                currentPrice,
                unrealizedPercent,
                position,
                tradePlan,
                result
        );

        return new AssetPositionResponse(
                position == null ? null : position.getId(),
                target.getId(),
                target.getSymbol(),
                target.getName(),
                target.getCurrency(),
                hasPosition,
                position == null || position.isActive(),
                quantity,
                averagePrice,
                currentPrice,
                investedAmount,
                marketValue,
                unrealizedProfit,
                unrealizedPercent,
                stopLossPrice,
                stopGap,
                takeProfitPrice,
                takeProfitGap,
                addBuyPrice,
                addBuyGap,
                position == null ? null : position.getMaxAdditionalBuyAmount(),
                position == null ? null : position.getTargetWeightPercent(),
                position == null ? null : position.getRiskBudgetPercent(),
                position == null ? null : position.getTrailingStopPercent(),
                decision.riskLevel(),
                decision.signal(),
                decision.summary(),
                decision.actionItems(),
                position == null ? null : position.getNote(),
                position == null ? null : position.getCreatedAt(),
                position == null ? null : position.getUpdatedAt()
        );
    }

    private Decision decision(
            boolean hasPosition,
            BigDecimal currentPrice,
            Double unrealizedPercent,
            AssetPosition position,
            TradePlanDto tradePlan,
            RecommendationResult result
    ) {
        List<String> items = new ArrayList<>();
        String systemAction = tradePlan == null ? "WAIT" : tradePlan.nowAction();
        double score = result == null ? 0 : result.signalScore();

        if (!hasPosition) {
            if ("BUY_NOW".equals(systemAction)) {
                items.add("보유 수량이 없으므로 진입 전 예산과 손절가를 먼저 확정하세요.");
                return new Decision("관찰", "신규 매수 후보", "보유 자산은 없지만 현재 분석은 매수 우위입니다.", items);
            }
            if ("BUY_ON_PULLBACK".equals(systemAction)) {
                items.add("눌림 기준가에 알림을 두고 추격 매수는 피하세요.");
                return new Decision("관찰", "진입 대기", "보유 자산은 없고 현재는 눌림 매수 대기 구간입니다.", items);
            }
            if ("BUY_WATCH".equals(systemAction)) {
                items.add("관심 신호가 매수 기준을 넘는지 확인한 뒤 진입 여부를 결정하세요.");
                return new Decision("낮음", "매수 관심", "보유 자산은 없고 현재는 매수 후보로 관찰할 구간입니다.", items);
            }
            return new Decision("낮음", "보유 없음", "현재 등록된 보유 수량이 없습니다.", List.of("보유 중이면 수량과 평균단가를 등록해야 손절/추가매수 판단이 정확해집니다."));
        }

        if (position != null && currentPrice != null && position.getStopLossPrice() != null
                && currentPrice.compareTo(position.getStopLossPrice()) <= 0) {
            items.add("설정한 손절가를 이탈했습니다. 계획된 비중 축소 또는 청산 여부를 우선 확인하세요.");
            return new Decision("높음", "손절 우선", "현재가가 사용자가 설정한 손절 기준 이하입니다.", items);
        }

        if (position != null && currentPrice != null && position.getTakeProfitPrice() != null
                && currentPrice.compareTo(position.getTakeProfitPrice()) >= 0) {
            items.add("목표가 도달 구간입니다. 일부 익절 후 잔여 물량의 추적 손절을 갱신하세요.");
            return new Decision("중간", "익절/비중 축소", "현재가가 설정한 익절 기준 이상입니다.", items);
        }

        if ("SELL_NOW".equals(systemAction) || "SELL_OR_AVOID".equals(systemAction)) {
            items.add("분석 신호가 약해졌습니다. 신규 추가매수보다 비중 축소 또는 방어 계획을 우선하세요.");
            return new Decision("높음", "비중 축소", "보유 중인 종목에 매도/회피 신호가 발생했습니다.", items);
        }

        if ("SELL_WATCH".equals(systemAction)) {
            items.add("보유는 가능하지만 손절가, 비중, 추가매수 금지 조건을 먼저 확인하세요.");
            return new Decision("중간", "보유 점검", "보유 중인 종목에 매도 주의 신호가 나타났습니다.", items);
        }

        if (position != null && currentPrice != null && position.getAddBuyPrice() != null
                && currentPrice.compareTo(position.getAddBuyPrice()) <= 0 && score >= thresholdService.current().sell()) {
            String budget = position.getMaxAdditionalBuyAmount() == null ? "설정된 추가매수 한도 없음" : "추가매수 한도 " + format(position.getMaxAdditionalBuyAmount());
            items.add(budget + ". 손절가와 총 보유 비중을 확인한 뒤 분할 접근하세요.");
            return new Decision("중간", "추가매수 검토", "현재가가 추가매수 기준에 도달했고 분석 신호가 급격히 훼손되지는 않았습니다.", items);
        }

        if (unrealizedPercent != null && unrealizedPercent <= -8) {
            items.add("평가손실이 커지고 있습니다. 손절가를 재확인하고 물타기보다 리스크 한도를 우선하세요.");
            return new Decision("높음", "방어 관리", "평균단가 대비 손실 구간입니다.", items);
        }

        if (unrealizedPercent != null && unrealizedPercent >= 12) {
            items.add("수익 구간입니다. 익절가 또는 추적 손절 비율을 상향 조정할지 검토하세요.");
            return new Decision("중간", "이익 보호", "평균단가 대비 충분한 수익 구간입니다.", items);
        }

        if ("BUY_NOW".equals(systemAction) || "BUY_ON_PULLBACK".equals(systemAction) || "BUY_WATCH".equals(systemAction)) {
            items.add("기존 보유분은 유지하되 추가 매수는 설정한 기준가와 한도 안에서만 검토하세요.");
            return new Decision("낮음", "보유 유지", "보유 중이며 분석 신호가 우호적입니다.", items);
        }

        return new Decision("낮음", "보유 관망", "보유 중이며 현재는 명확한 손절/익절/추가매수 조건이 아닙니다.", items);
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private Double percent(BigDecimal numerator, BigDecimal denominator) {
        if (!positive(denominator)) {
            return null;
        }
        return numerator.multiply(ONE_HUNDRED).divide(denominator, 4, RoundingMode.HALF_UP).doubleValue();
    }

    private Double gapPercent(BigDecimal currentPrice, BigDecimal targetPrice) {
        if (!positive(currentPrice) || !positive(targetPrice)) {
            return null;
        }
        return targetPrice.subtract(currentPrice)
                .multiply(ONE_HUNDRED)
                .divide(currentPrice, 4, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private String format(BigDecimal value) {
        if (value == null) {
            return "-";
        }
        return value.stripTrailingZeros().toPlainString();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record Decision(String riskLevel, String signal, String summary, List<String> actionItems) {
    }
}
