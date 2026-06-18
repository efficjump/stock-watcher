package com.stockwatcher.service;

import com.stockwatcher.domain.AssetPosition;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.TradeExecutionLog;
import com.stockwatcher.dto.TradeExecutionRequest;
import com.stockwatcher.dto.TradeExecutionResponse;
import com.stockwatcher.repository.AssetPositionRepository;
import com.stockwatcher.repository.TradeExecutionLogRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class TradeExecutionService {
    private static final int MONEY_SCALE = 8;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final TradeExecutionLogRepository tradeRepository;
    private final AssetPositionRepository positionRepository;
    private final StockTargetService stockTargetService;

    public TradeExecutionService(
            TradeExecutionLogRepository tradeRepository,
            AssetPositionRepository positionRepository,
            StockTargetService stockTargetService
    ) {
        this.tradeRepository = tradeRepository;
        this.positionRepository = positionRepository;
        this.stockTargetService = stockTargetService;
    }

    @Transactional
    public List<TradeExecutionResponse> list(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        return tradeRepository.findTop60ByStockTargetOrderByExecutedAtDesc(target).stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public TradeExecutionResponse create(Long targetId, TradeExecutionRequest request) {
        StockTarget target = stockTargetService.getEntity(targetId);
        TradeExecutionLog log = new TradeExecutionLog();
        log.setStockTarget(target);
        apply(log, request);
        TradeExecutionLog saved = tradeRepository.save(log);
        rebuildPosition(target);
        return response(saved);
    }

    @Transactional
    public TradeExecutionResponse update(Long targetId, Long tradeId, TradeExecutionRequest request) {
        StockTarget target = stockTargetService.getEntity(targetId);
        TradeExecutionLog log = tradeRepository.findByIdAndStockTarget(tradeId, target)
                .orElseThrow(() -> new IllegalArgumentException("거래 로그를 찾을 수 없습니다."));
        apply(log, request);
        TradeExecutionLog saved = tradeRepository.save(log);
        rebuildPosition(target);
        return response(saved);
    }

    @Transactional
    public void delete(Long targetId, Long tradeId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        TradeExecutionLog log = tradeRepository.findByIdAndStockTarget(tradeId, target)
                .orElseThrow(() -> new IllegalArgumentException("거래 로그를 찾을 수 없습니다."));
        tradeRepository.delete(log);
        rebuildPosition(target);
    }

    @Transactional
    public void deleteByStockTarget(StockTarget target) {
        tradeRepository.deleteByStockTarget(target);
    }

    private void apply(TradeExecutionLog log, TradeExecutionRequest request) {
        log.setAction(normalizeAction(request.action()));
        log.setQuantity(positive(request.quantity(), "거래 수량은 0보다 커야 합니다."));
        log.setPrice(positive(request.price(), "체결가는 0보다 커야 합니다."));
        log.setFeeAmount(nonNegative(request.feeAmount()));
        log.setSlippageAmount(nonNegative(request.slippageAmount()));
        log.setSourceType(normalizeSource(request.sourceType()));
        log.setSourceRef(blankToNull(request.sourceRef()));
        log.setNote(blankToNull(request.note()));
        log.setExecutedAt(request.executedAt() == null ? Instant.now() : request.executedAt());
    }

    private void rebuildPosition(StockTarget target) {
        List<TradeExecutionLog> logs = tradeRepository.findByStockTargetOrderByExecutedAtAsc(target);
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal averagePrice = BigDecimal.ZERO;

        for (TradeExecutionLog log : logs) {
            BigDecimal tradeQuantity = scale(log.getQuantity());
            BigDecimal price = scale(log.getPrice());
            BigDecimal fee = scale(defaultZero(log.getFeeAmount()));
            BigDecimal slippage = scale(defaultZero(log.getSlippageAmount()));
            if ("BUY".equals(log.getAction())) {
                BigDecimal currentBasis = quantity.multiply(averagePrice);
                BigDecimal tradeBasis = tradeQuantity.multiply(price).add(fee).add(slippage);
                quantity = quantity.add(tradeQuantity);
                averagePrice = quantity.compareTo(BigDecimal.ZERO) == 0
                        ? BigDecimal.ZERO
                        : currentBasis.add(tradeBasis).divide(quantity, MONEY_SCALE, RoundingMode.HALF_UP);
                log.setRealizedProfitAmount(null);
                log.setRealizedProfitPercent(null);
                continue;
            }

            if (tradeQuantity.compareTo(quantity) > 0) {
                throw new IllegalArgumentException("%s 매도 수량이 현재 보유 수량을 초과합니다.".formatted(target.getSymbol()));
            }
            BigDecimal grossProfit = tradeQuantity.multiply(price.subtract(averagePrice));
            BigDecimal realized = grossProfit.subtract(fee).subtract(slippage);
            BigDecimal basis = tradeQuantity.multiply(averagePrice);
            log.setRealizedProfitAmount(scale(realized));
            log.setRealizedProfitPercent(percent(realized, basis));
            quantity = quantity.subtract(tradeQuantity);
            if (quantity.compareTo(BigDecimal.ZERO) == 0) {
                averagePrice = BigDecimal.ZERO;
            }
        }

        AssetPosition position = positionRepository.findByStockTarget(target)
                .orElseGet(() -> {
                    AssetPosition created = new AssetPosition();
                    created.setStockTarget(target);
                    return created;
                });
        position.setQuantity(scale(quantity));
        position.setAveragePrice(scale(averagePrice));
        position.setActive(true);
        positionRepository.save(position);
        if (!logs.isEmpty()) {
            target.setLastPrice(logs.get(logs.size() - 1).getPrice());
        }
    }

    private TradeExecutionResponse response(TradeExecutionLog log) {
        BigDecimal gross = scale(log.getQuantity()).multiply(scale(log.getPrice()));
        BigDecimal costs = scale(defaultZero(log.getFeeAmount())).add(scale(defaultZero(log.getSlippageAmount())));
        BigDecimal net = "BUY".equals(log.getAction()) ? gross.add(costs) : gross.subtract(costs);
        return new TradeExecutionResponse(
                log.getId(),
                log.getStockTarget().getId(),
                log.getStockTarget().getSymbol(),
                log.getAction(),
                log.getQuantity(),
                log.getPrice(),
                log.getFeeAmount(),
                log.getSlippageAmount(),
                scale(gross),
                scale(net),
                log.getRealizedProfitAmount(),
                log.getRealizedProfitPercent(),
                log.getSourceType(),
                log.getSourceRef(),
                log.getNote(),
                log.getExecutedAt(),
                log.getCreatedAt(),
                log.getUpdatedAt()
        );
    }

    private String normalizeAction(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("거래 액션은 필수입니다.");
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "BUY", "ADD" -> "BUY";
            case "SELL", "TRIM" -> "SELL";
            default -> throw new IllegalArgumentException("지원하는 거래 액션은 BUY 또는 SELL입니다.");
        };
    }

    private String normalizeSource(String value) {
        if (value == null || value.isBlank()) {
            return "MANUAL";
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return normalized.length() > 48 ? normalized.substring(0, 48) : normalized;
    }

    private BigDecimal positive(BigDecimal value, String message) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(message);
        }
        return scale(value);
    }

    private BigDecimal nonNegative(BigDecimal value) {
        BigDecimal parsed = defaultZero(value);
        if (parsed.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("비용은 0 이상이어야 합니다.");
        }
        return scale(parsed);
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private Double percent(BigDecimal value, BigDecimal base) {
        if (base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return value.multiply(ONE_HUNDRED)
                .divide(base, 6, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
