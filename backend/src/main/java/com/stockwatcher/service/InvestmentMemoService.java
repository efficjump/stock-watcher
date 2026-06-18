package com.stockwatcher.service;

import com.stockwatcher.domain.InvestmentMemo;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.InvestmentMemoRequest;
import com.stockwatcher.dto.InvestmentMemoResponse;
import com.stockwatcher.repository.InvestmentMemoRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class InvestmentMemoService {
    private final InvestmentMemoRepository memoRepository;
    private final StockTargetService stockTargetService;
    private final MarketDataService marketDataService;
    private final AiClientService aiClientService;

    public InvestmentMemoService(
            InvestmentMemoRepository memoRepository,
            StockTargetService stockTargetService,
            MarketDataService marketDataService,
            AiClientService aiClientService
    ) {
        this.memoRepository = memoRepository;
        this.stockTargetService = stockTargetService;
        this.marketDataService = marketDataService;
        this.aiClientService = aiClientService;
    }

    @Transactional
    public List<InvestmentMemoResponse> list(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        return memoRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target).stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public InvestmentMemoResponse create(Long targetId, InvestmentMemoRequest request) {
        StockTarget target = stockTargetService.getEntity(targetId);
        InvestmentMemo memo = new InvestmentMemo();
        memo.setStockTarget(target);
        apply(memo, request);
        return response(memoRepository.save(memo));
    }

    @Transactional
    public InvestmentMemoResponse update(Long targetId, Long memoId, InvestmentMemoRequest request) {
        StockTarget target = stockTargetService.getEntity(targetId);
        InvestmentMemo memo = memoRepository.findByIdAndStockTarget(memoId, target)
                .orElseThrow(() -> new IllegalArgumentException("투자 메모를 찾을 수 없습니다."));
        apply(memo, request);
        return response(memoRepository.save(memo));
    }

    @Transactional
    public void delete(Long targetId, Long memoId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        InvestmentMemo memo = memoRepository.findByIdAndStockTarget(memoId, target)
                .orElseThrow(() -> new IllegalArgumentException("투자 메모를 찾을 수 없습니다."));
        memoRepository.delete(memo);
    }

    @Transactional
    public InvestmentMemoResponse review(Long targetId, Long memoId, boolean includeAi) {
        StockTarget target = stockTargetService.getEntity(targetId);
        InvestmentMemo memo = memoRepository.findByIdAndStockTarget(memoId, target)
                .orElseThrow(() -> new IllegalArgumentException("투자 메모를 찾을 수 없습니다."));
        BigDecimal actualPrice = currentPrice(target);
        memo.setActualPrice(actualPrice);
        memo.setOutcomePercent(outcomePercent(memo.getDecisionAction(), memo.getPlannedPrice(), actualPrice));
        memo.setReviewedAt(Instant.now());
        memo.setReviewSummary(reviewSummary(memo, actualPrice, includeAi));
        return response(memoRepository.save(memo));
    }

    public InvestmentMemoResponse response(InvestmentMemo memo) {
        return new InvestmentMemoResponse(
                memo.getId(),
                memo.getStockTarget().getId(),
                memo.getStockTarget().getSymbol(),
                memo.getTitle(),
                memo.getBody(),
                memo.getStatus(),
                memo.getDueAt(),
                memo.getSourceUrl(),
                memo.getLinkedThemeName(),
                memo.getDecisionAction(),
                memo.getPlannedPrice(),
                memo.getPlannedQuantity(),
                memo.getActualPrice(),
                memo.getOutcomePercent(),
                memo.getReviewSummary(),
                memo.getReviewedAt(),
                memo.getCreatedAt(),
                memo.getUpdatedAt()
        );
    }

    private void apply(InvestmentMemo memo, InvestmentMemoRequest request) {
        memo.setTitle(requiredTrim(request.title(), "메모 제목은 필수입니다."));
        memo.setBody(blankToNull(request.body()));
        memo.setStatus(normalizeStatus(request.status()));
        memo.setDueAt(request.dueAt());
        memo.setSourceUrl(blankToNull(request.sourceUrl()));
        memo.setLinkedThemeName(blankToNull(request.linkedThemeName()));
        memo.setDecisionAction(normalizeDecisionAction(request.decisionAction()));
        memo.setPlannedPrice(request.plannedPrice());
        memo.setPlannedQuantity(request.plannedQuantity());
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "OPEN";
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "OPEN", "WATCH", "DONE", "ARCHIVED" -> normalized;
            default -> "OPEN";
        };
    }

    private String normalizeDecisionAction(String action) {
        if (action == null || action.isBlank()) {
            return null;
        }
        String normalized = action.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "BUY", "SELL", "HOLD", "WATCH", "TRIM", "ADD" -> normalized;
            default -> "WATCH";
        };
    }

    private BigDecimal currentPrice(StockTarget target) {
        try {
            MarketSeries series = marketDataService.fetchSeries(target.getSymbol(), "5d", "1d");
            if (series.regularMarketPrice() != null) {
                return series.regularMarketPrice();
            }
            List<CandleDto> candles = series.candles();
            return BigDecimal.valueOf(candles.get(candles.size() - 1).close());
        } catch (Exception ignored) {
            return target.getLastPrice();
        }
    }

    private Double outcomePercent(String action, BigDecimal plannedPrice, BigDecimal actualPrice) {
        if (!positive(plannedPrice) || !positive(actualPrice)) {
            return null;
        }
        BigDecimal diff = actualPrice.subtract(plannedPrice);
        if ("SELL".equals(action) || "TRIM".equals(action)) {
            diff = plannedPrice.subtract(actualPrice);
        }
        return diff.multiply(BigDecimal.valueOf(100))
                .divide(plannedPrice, 4, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private String reviewSummary(InvestmentMemo memo, BigDecimal actualPrice, boolean includeAi) {
        String fallback = "%s 결정 기준가 %s, 현재가 %s, 결과 %s%%입니다. 원래 무효화 조건과 현재 신호를 비교해 다음 행동을 정하세요."
                .formatted(
                        memo.getDecisionAction() == null ? "관찰" : memo.getDecisionAction(),
                        valueOrDash(memo.getPlannedPrice()),
                        valueOrDash(actualPrice),
                        memo.getOutcomePercent() == null ? "-" : "%.2f".formatted(memo.getOutcomePercent())
                );
        if (!includeAi) {
            return fallback;
        }
        String ai = aiClientService.reviewInvestmentDecision(memo, actualPrice);
        return ai == null || ai.startsWith("AI ") ? fallback : ai;
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private String valueOrDash(BigDecimal value) {
        return value == null ? "-" : value.stripTrailingZeros().toPlainString();
    }

    private String requiredTrim(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
