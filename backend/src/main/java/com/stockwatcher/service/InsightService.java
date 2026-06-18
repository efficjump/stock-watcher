package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.AnalysisRun;
import com.stockwatcher.domain.InvestmentMemo;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.ThemeResearchRun;
import com.stockwatcher.dto.AlertSignalDto;
import com.stockwatcher.dto.AssetPositionResponse;
import com.stockwatcher.dto.CandidateInsightDto;
import com.stockwatcher.dto.ChartEventDto;
import com.stockwatcher.dto.PortfolioDashboardDto;
import com.stockwatcher.dto.PortfolioExposureDto;
import com.stockwatcher.dto.SignalTimelineItemDto;
import com.stockwatcher.dto.ThemeNewsItemDto;
import com.stockwatcher.dto.ThemePerformanceDto;
import com.stockwatcher.dto.ThemeStockRecommendationDto;
import com.stockwatcher.repository.AnalysisRunRepository;
import com.stockwatcher.repository.InvestmentMemoRepository;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.repository.ThemeResearchRunRepository;
import com.stockwatcher.security.CurrentUserService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class InsightService {
    private static final TypeReference<List<ThemeNewsItemDto>> ARTICLE_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ThemeStockRecommendationDto>> RECOMMENDATION_LIST_TYPE = new TypeReference<>() {
    };

    private final StockTargetRepository stockTargetRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final ThemeResearchRunRepository themeResearchRunRepository;
    private final InvestmentMemoRepository memoRepository;
    private final AssetPositionService assetPositionService;
    private final MarketDataService marketDataService;
    private final RecommendationThresholdService thresholdService;
    private final SystemSettingService settings;
    private final CurrentUserService currentUserService;
    private final AlertActionItemService actionItemService;
    private final ObjectMapper objectMapper;

    public InsightService(
            StockTargetRepository stockTargetRepository,
            AnalysisRunRepository analysisRunRepository,
            ThemeResearchRunRepository themeResearchRunRepository,
            InvestmentMemoRepository memoRepository,
            AssetPositionService assetPositionService,
            MarketDataService marketDataService,
            RecommendationThresholdService thresholdService,
            SystemSettingService settings,
            CurrentUserService currentUserService,
            AlertActionItemService actionItemService,
            ObjectMapper objectMapper
    ) {
        this.stockTargetRepository = stockTargetRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.themeResearchRunRepository = themeResearchRunRepository;
        this.memoRepository = memoRepository;
        this.assetPositionService = assetPositionService;
        this.marketDataService = marketDataService;
        this.thresholdService = thresholdService;
        this.settings = settings;
        this.currentUserService = currentUserService;
        this.actionItemService = actionItemService;
        this.objectMapper = objectMapper;
    }

    public PortfolioDashboardDto portfolio() {
        List<AssetPositionResponse> positions = assetPositionService.list().stream()
                .filter(AssetPositionResponse::hasPosition)
                .toList();
        BigDecimal invested = sumMoney(positions.stream().map(AssetPositionResponse::investedAmount).toList());
        BigDecimal marketValue = sumMoney(positions.stream().map(AssetPositionResponse::marketValue).toList());
        BigDecimal profit = marketValue.subtract(invested);
        Double profitPercent = positive(invested) ? percent(profit, invested) : null;
        List<AlertSignalDto> alerts = alerts();
        var actionItems = actionItemService.syncWithAlerts(alerts);
        return new PortfolioDashboardDto(
                scale(invested),
                scale(marketValue),
                scale(profit),
                profitPercent,
                riskScore(positions, alerts),
                exposures(positions),
                alerts.stream().limit(8).toList(),
                actionItems.stream().limit(12).toList(),
                promotionCandidates().stream().limit(8).toList(),
                themePerformance().stream().limit(8).toList()
        );
    }

    public List<AlertSignalDto> alerts() {
        List<AlertSignalDto> alerts = new ArrayList<>();
        Long ownerId = currentUserService.requireUserId();
        List<StockTarget> targets = stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser());
        List<AssetPositionResponse> positions = new ArrayList<>();
        for (StockTarget target : targets) {
            List<AnalysisRun> runs = analysisRunRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target);
            latestSignal(target, runs)
                    .filter(this::alertWorthy)
                    .ifPresent(signal -> alerts.add(new AlertSignalDto(
                            "signal:%s".formatted(signal.id()),
                            signal.severity(),
                            signal.title(),
                            signal.message(),
                            signal.symbol(),
                            null,
                            signal.score(),
                            signal.createdAt()
                    )));
            AssetPositionResponse position = assetPositionService.get(target.getId());
            if (position.hasPosition()) {
                positions.add(position);
            }
            positionAlerts(position, alerts);
            staleAnalysisAlert(target, alerts);
        }

        portfolioRiskAlerts(positions, alerts);
        providerQualityAlerts(alerts);

        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(ownerId)) {
            for (ThemeNewsItemDto article : readArticles(run).stream().limit(12).toList()) {
                Double score = article.impactScore();
                if (score != null && Math.abs(score) >= 0.65) {
                    String symbol = firstSymbol(article);
                    alerts.add(new AlertSignalDto(
                            "news:%d:%s".formatted(run.getId(), articleKey(article)),
                            score > 0 ? "positive" : "danger",
                            score > 0 ? "강한 호재 기사" : "강한 악재 기사",
                            "%s · %s".formatted(article.title(), article.impactReason() == null ? "영향 점수 " + score : article.impactReason()),
                            symbol,
                            firstNonBlank(article.themeName(), run.getThemeName()),
                            score,
                            article.publishedAt() == null ? run.getCreatedAt() : article.publishedAt()
                    ));
                }
            }
        }

        return alerts.stream()
                .sorted(Comparator
                        .comparing((AlertSignalDto item) -> severityRank(item.severity()), Comparator.reverseOrder())
                        .thenComparing(AlertSignalDto::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(40)
                .toList();
    }

    public List<SignalTimelineItemDto> stockSignalTimeline(Long targetId) {
        StockTarget target = stockTargetRepository.findByIdAndOwner(targetId, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("종목을 찾을 수 없습니다."));
        return signalTimeline(target, analysisRunRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target));
    }

    public List<CandidateInsightDto> promotionCandidates() {
        Map<String, CandidateAccumulator> candidates = new LinkedHashMap<>();
        Map<String, StockTarget> registered = registeredTargets();

        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            List<ThemeStockRecommendationDto> recommendations = readRecommendations(run);
            for (ThemeStockRecommendationDto item : recommendations) {
                String key = symbolKey(item.symbol());
                if (key.isBlank()) {
                    continue;
                }
                boolean alreadyRegistered = item.registered() || registered.containsKey(key);
                CandidateAccumulator candidate = candidates.computeIfAbsent(
                        key,
                        ignored -> new CandidateAccumulator(key, item.name(), run.getThemeName(), alreadyRegistered)
                );
                candidate.add(item, run);
            }
        }
        Map<String, String> resolvedNames = new LinkedHashMap<>();
        for (CandidateAccumulator candidate : candidates.values()) {
            StockTarget target = registered.get(candidate.symbol);
            candidate.fillName(target == null ? null : target.getName());
            if (candidate.name == null || candidate.name.isBlank()) {
                String resolvedName = resolvedNames.get(candidate.symbol);
                if (!resolvedNames.containsKey(candidate.symbol)) {
                    resolvedName = marketDataService.searchExactQuoteName(candidate.symbol).orElse("");
                    resolvedNames.put(candidate.symbol, resolvedName);
                }
                candidate.fillName(resolvedName);
            }
        }

        return candidates.values().stream()
                .map(CandidateAccumulator::toDto)
                .sorted(Comparator
                        .comparing(CandidateInsightDto::registered)
                        .thenComparing(CandidateInsightDto::detections, Comparator.reverseOrder())
                        .thenComparing(item -> nullToZero(item.bestSignalScore()), Comparator.reverseOrder())
                        .thenComparing(item -> nullToZero(item.averageThemeRelevanceScore()), Comparator.reverseOrder()))
                .limit(30)
                .toList();
    }

    public List<ThemePerformanceDto> themePerformance() {
        Map<Long, List<ThemeResearchRun>> byTheme = new LinkedHashMap<>();
        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            byTheme.computeIfAbsent(run.getThemeWatch().getId(), ignored -> new ArrayList<>()).add(run);
        }

        List<ThemePerformanceDto> results = new ArrayList<>();
        for (Map.Entry<Long, List<ThemeResearchRun>> entry : byTheme.entrySet()) {
            List<ThemeResearchRun> runs = entry.getValue();
            String themeName = runs.get(0).getThemeName();
            List<ThemeStockRecommendationDto> allRecommendations = runs.stream()
                    .flatMap(run -> readRecommendations(run).stream())
                    .toList();
            long buySignals = allRecommendations.stream()
                    .filter(item -> nullToDefault(item.recommendationLevel(), 0) >= 4)
                    .count();
            PriceMove topMove = topMove(allRecommendations);
            results.add(new ThemePerformanceDto(
                    entry.getKey(),
                    themeName,
                    runs.size(),
                    (int) allRecommendations.stream().map(ThemeStockRecommendationDto::symbol).filter(Objects::nonNull).distinct().count(),
                    average(runs.stream().map(ThemeResearchRun::getSentimentScore).toList()),
                    average(runs.stream().map(ThemeResearchRun::getOpportunityScore).toList()),
                    allRecommendations.isEmpty() ? null : round((buySignals * 100.0) / allRecommendations.size()),
                    topMove.symbol(),
                    topMove.returnPercent()
            ));
        }
        return results.stream()
                .sorted(Comparator
                        .comparing(ThemePerformanceDto::averageOpportunityScore, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ThemePerformanceDto::runCount, Comparator.reverseOrder()))
                .toList();
    }

    public List<ChartEventDto> stockEvents(Long targetId) {
        StockTarget target = stockTargetRepository.findByIdAndOwner(targetId, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("종목을 찾을 수 없습니다."));
        List<ChartEventDto> events = new ArrayList<>();
        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            for (ThemeNewsItemDto article : readArticles(run)) {
                if (!matchesArticle(article, target)) {
                    continue;
                }
                events.add(new ChartEventDto(
                        "article:%d:%s".formatted(run.getId(), articleKey(article)),
                        "NEWS",
                        tone(article.impactScore(), article.impactLabel()),
                        shortLabel(article.impactLabel(), article.impactScore()),
                        article.title(),
                        firstNonBlank(article.impactReason(), article.snippet()),
                        article.url(),
                        firstNonBlank(article.themeName(), run.getThemeName()),
                        article.source(),
                        article.impactScore(),
                        article.publishedAt() == null ? run.getCreatedAt() : article.publishedAt()
                ));
            }
        }

        for (InvestmentMemo memo : memoRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target)) {
            events.add(new ChartEventDto(
                    "memo:%d".formatted(memo.getId()),
                    "MEMO",
                    "neutral",
                    "메모",
                    memo.getTitle(),
                    memo.getBody(),
                    memo.getSourceUrl(),
                    memo.getLinkedThemeName(),
                    null,
                    null,
                    memo.getDueAt() == null ? memo.getCreatedAt() : memo.getDueAt()
            ));
        }

        return events.stream()
                .filter(event -> event.time() != null)
                .sorted(Comparator.comparing(ChartEventDto::time).reversed())
                .limit(80)
                .toList();
    }

    private List<SignalTimelineItemDto> signalTimeline(StockTarget target, List<AnalysisRun> runs) {
        if (runs.isEmpty()) {
            return List.of();
        }

        RecommendationThresholds thresholds = thresholdService.current();
        MoveStats moveStats = moveStats(runs);
        List<SignalTimelineItemDto> timeline = new ArrayList<>();
        for (int index = 0; index < runs.size(); index++) {
            AnalysisRun run = runs.get(index);
            AnalysisRun previous = index + 1 < runs.size() ? runs.get(index + 1) : null;
            signalItem(target, run, previous, thresholds, moveStats, index == 0)
                    .ifPresent(timeline::add);
        }
        return timeline.stream().limit(30).toList();
    }

    private Optional<SignalTimelineItemDto> latestSignal(StockTarget target, List<AnalysisRun> runs) {
        if (runs.isEmpty()) {
            return Optional.empty();
        }
        RecommendationThresholds thresholds = thresholdService.current();
        return signalItem(
                target,
                runs.get(0),
                runs.size() > 1 ? runs.get(1) : null,
                thresholds,
                moveStats(runs),
                true
        );
    }

    private Optional<SignalTimelineItemDto> signalItem(
            StockTarget target,
            AnalysisRun run,
            AnalysisRun previous,
            RecommendationThresholds thresholds,
            MoveStats moveStats,
            boolean latest
    ) {
        double score = nullToZero(run.getSignalScore());
        double confidence = confidence(run.getConfidence());
        String action = thresholds.nowAction(score, confidence);
        String previousAction = previous == null ? null : thresholds.nowAction(nullToZero(previous.getSignalScore()), confidence(previous.getConfidence()));
        boolean actionChanged = previousAction == null || !action.equals(previousAction);
        boolean priceShock = moveStats.isShock(run.getChangePercent());
        boolean watchedSignal = score >= thresholds.watchBuy() || score <= thresholds.watchSell();
        boolean tradeSignal = thresholds.isTradeSignal(score);

        if (!latest && !actionChanged && !priceShock && !watchedSignal && !tradeSignal) {
            return Optional.empty();
        }

        SignalTone tone = signalTone(run, thresholds, action, priceShock);
        Integer level = run.getRecommendationLevel() == null ? thresholds.level(score) : run.getRecommendationLevel();
        return Optional.of(new SignalTimelineItemDto(
                "analysis:%d".formatted(run.getId()),
                target.getId(),
                target.getSymbol(),
                tone.severity(),
                tone.direction(),
                action,
                thresholds.actionLabel(action),
                tone.title(),
                signalMessage(run, score, confidence, moveStats, priceShock),
                run.getChartRange(),
                run.getChartInterval(),
                run.getPrice(),
                round(run.getChangePercent()),
                round(score),
                round(confidence),
                level,
                run.getCreatedAt()
        ));
    }

    private SignalTone signalTone(AnalysisRun run, RecommendationThresholds thresholds, String action, boolean priceShock) {
        double score = nullToZero(run.getSignalScore());
        double change = nullToZero(run.getChangePercent());
        boolean buyWatch = score >= thresholds.watchBuy();
        boolean sellWatch = score <= thresholds.watchSell();

        if (priceShock && change < 0 && buyWatch) {
            return new SignalTone("positive", "BUY", "급락 후 단타 반등 후보");
        }
        if (priceShock && change < 0 && sellWatch) {
            return new SignalTone("danger", "SELL", "급락 지속/회피 신호");
        }
        if (priceShock && change < 0) {
            return new SignalTone("warning", "WATCH", "급락 감시 신호");
        }
        if (priceShock && change > 0 && buyWatch) {
            return new SignalTone("positive", "BUY", "급등 추세 신호");
        }
        if (priceShock && change > 0) {
            return new SignalTone("warning", "WATCH", "급등 과열 감시");
        }

        return switch (action) {
            case "BUY_NOW" -> new SignalTone("positive", "BUY", "강한 매수 타이밍");
            case "BUY_ON_PULLBACK" -> new SignalTone("positive", "BUY", "눌림 매수 대기");
            case "BUY_WATCH" -> new SignalTone("positive", "BUY", "매수 관심 전환");
            case "SELL_WATCH" -> new SignalTone("warning", "SELL", "매도 주의 전환");
            case "SELL_OR_AVOID" -> new SignalTone("danger", "SELL", "매도/회피 신호");
            case "SELL_NOW" -> new SignalTone("danger", "SELL", "강한 매도 타이밍");
            default -> new SignalTone("neutral", "WATCH", "관망 유지");
        };
    }

    private String signalMessage(AnalysisRun run, double score, double confidence, MoveStats moveStats, boolean priceShock) {
        String basis = "점수 %.2f · 신뢰도 %.0f%%".formatted(score, confidence * 100.0);
        String move = run.getChangePercent() == null ? "변동률 미확인" : "변동률 %.2f%%".formatted(run.getChangePercent());
        if (priceShock) {
            return "%s · 급변 기준 %.2f%% 초과 · %s".formatted(move, moveStats.triggerThreshold(run.getChangePercent()), basis);
        }
        return "%s · %s".formatted(move, basis);
    }

    private MoveStats moveStats(List<AnalysisRun> runs) {
        List<Double> moves = runs.stream()
                .map(AnalysisRun::getChangePercent)
                .filter(value -> value != null && !value.isNaN() && !value.isInfinite())
                .map(Math::abs)
                .toList();
        double configuredMinimum = settingDouble("alert.priceShockMinPercent", 3.0, 0.1, 30.0);
        double sensitivity = settingDouble("alert.priceShockSensitivity", 1.0, 0.1, 5.0);
        if (moves.size() < 4) {
            return new MoveStats(configuredMinimum, configuredMinimum);
        }
        double averageMove = moves.stream().mapToDouble(Double::doubleValue).average().orElse(configuredMinimum);
        double variance = moves.stream()
                .mapToDouble(move -> Math.pow(move - averageMove, 2))
                .average()
                .orElse(0);
        double deviation = Math.sqrt(variance);
        return new MoveStats(round(Math.max(configuredMinimum, averageMove + deviation * sensitivity)), configuredMinimum);
    }

    private boolean alertWorthy(SignalTimelineItemDto signal) {
        return signal != null && !"neutral".equals(signal.severity());
    }

    private void positionAlerts(AssetPositionResponse position, List<AlertSignalDto> alerts) {
        if (!position.hasPosition()) {
            return;
        }
        double stopWarningGap = settingDouble("risk.stopLossWarningGapPercent", 3.0, 0.1, 25.0);
        if (position.stopLossGapPercent() != null && position.stopLossGapPercent() <= stopWarningGap) {
            alerts.add(new AlertSignalDto(
                    "position:stop:%d".formatted(position.targetId()),
                    "danger",
                    "손절가 근접",
                    "%s 손절 기준까지 %.2f%%".formatted(positionDisplayName(position), position.stopLossGapPercent()),
                    position.symbol(),
                    null,
                    -position.stopLossGapPercent(),
                    Instant.now()
            ));
        }
        if (position.unrealizedProfitPercent() != null && position.unrealizedProfitPercent() <= -8) {
            alerts.add(new AlertSignalDto(
                    "position:loss:%d".formatted(position.targetId()),
                    "danger",
                    "평가손실 확대",
                    "%s 평가손익 %.2f%%".formatted(positionDisplayName(position), position.unrealizedProfitPercent()),
                    position.symbol(),
                    null,
                    position.unrealizedProfitPercent(),
                    Instant.now()
            ));
        }
    }

    private void staleAnalysisAlert(StockTarget target, List<AlertSignalDto> alerts) {
        if (!target.isActive()) {
            return;
        }
        if (target.getLastAnalyzedAt() == null) {
            alerts.add(new AlertSignalDto(
                    "data:first-analysis:%d".formatted(target.getId()),
                    "warning",
                    "첫 분석 필요",
                    "%s 분석 기록이 아직 없습니다.".formatted(firstNonBlank(target.getName(), target.getSymbol())),
                    target.getSymbol(),
                    null,
                    null,
                    Instant.now()
            ));
            return;
        }
        double multiplier = settingDouble("data.staleAnalysisMultiplier", 3.0, 1.0, 50.0);
        long staleSeconds = Math.max(60L, Math.round(target.getRefreshIntervalSeconds() * multiplier));
        if (target.getLastAnalyzedAt().isBefore(Instant.now().minusSeconds(staleSeconds))) {
            alerts.add(new AlertSignalDto(
                    "data:stale-analysis:%d".formatted(target.getId()),
                    "warning",
                    "분석 지연",
                    "%s 최근 분석이 설정 갱신 주기보다 늦어졌습니다.".formatted(firstNonBlank(target.getName(), target.getSymbol())),
                    target.getSymbol(),
                    null,
                    null,
                    target.getLastAnalyzedAt()
            ));
        }
        if (target.getLastPrice() == null) {
            alerts.add(new AlertSignalDto(
                    "data:missing-price:%d".formatted(target.getId()),
                    "danger",
                    "가격 데이터 없음",
                    "%s 최근 가격을 확인하지 못했습니다.".formatted(firstNonBlank(target.getName(), target.getSymbol())),
                    target.getSymbol(),
                    null,
                    null,
                    target.getLastAnalyzedAt()
            ));
        }
    }

    private void portfolioRiskAlerts(List<AssetPositionResponse> positions, List<AlertSignalDto> alerts) {
        BigDecimal total = sumMoney(positions.stream().map(AssetPositionResponse::marketValue).toList());
        if (!positive(total)) {
            return;
        }
        double maxSingle = settingDouble("risk.maxSinglePositionPercent", 35.0, 1.0, 100.0);
        for (AssetPositionResponse position : positions) {
            Double weight = percent(defaultZero(position.marketValue()), total);
            if (weight != null && weight > maxSingle) {
                alerts.add(new AlertSignalDto(
                        "risk:single:%d".formatted(position.targetId()),
                        "warning",
                        "단일 종목 비중 초과",
                        "%s 비중 %.1f%%가 한도 %.1f%%를 넘었습니다.".formatted(positionDisplayName(position), weight, maxSingle),
                        position.symbol(),
                        null,
                        weight,
                        Instant.now()
                ));
            }
            Double budget = position.riskBudgetPercent();
            Double portfolioRisk = portfolioStopRiskPercent(position, total);
            if (budget != null && portfolioRisk != null && portfolioRisk > budget) {
                alerts.add(new AlertSignalDto(
                        "risk:budget:%d".formatted(position.targetId()),
                        "danger",
                        "리스크 예산 초과",
                        "%s 손절 기준 손실 %.1f%%가 예산 %.1f%%를 넘었습니다.".formatted(positionDisplayName(position), portfolioRisk, budget),
                        position.symbol(),
                        null,
                        -portfolioRisk,
                        Instant.now()
                ));
            }
        }

        for (PortfolioExposureDto exposure : exposures(positions)) {
            if (exposure.percent() == null) {
                continue;
            }
            double limit = "theme".equals(exposure.type())
                    ? settingDouble("risk.maxThemeExposurePercent", 45.0, 1.0, 100.0)
                    : settingDouble("risk.maxCurrencyExposurePercent", 70.0, 1.0, 100.0);
            if (exposure.percent() > limit) {
                alerts.add(new AlertSignalDto(
                        "risk:exposure:%s:%s".formatted(exposure.type(), exposure.name()),
                        "warning",
                        exposureLabel(exposure.type()) + " 노출 초과",
                        "%s 노출 %.1f%%가 한도 %.1f%%를 넘었습니다.".formatted(exposure.name(), exposure.percent(), limit),
                        null,
                        "theme".equals(exposure.type()) ? exposure.name() : null,
                        exposure.percent(),
                        Instant.now()
                ));
            }
        }
    }

    private void providerQualityAlerts(List<AlertSignalDto> alerts) {
        double maxFailureRate = settingDouble("data.maxProviderFailureRatePercent", 35.0, 0.0, 100.0);
        double maxLatencyMs = settingDouble("data.maxProviderLatencyMs", 2500.0, 0.0, 60000.0);
        for (var provider : marketDataService.providerStatuses()) {
            long attempts = provider.successCount() + provider.failureCount();
            double failureRate = attempts == 0 ? 0 : provider.failureCount() * 100.0 / attempts;
            if (!"OK".equalsIgnoreCase(provider.status()) && !"READY".equalsIgnoreCase(provider.status())) {
                alerts.add(new AlertSignalDto(
                        "data:provider-status:%s".formatted(provider.providerKey()),
                        "danger",
                        "시장 데이터 공급자 실패",
                        "%s 상태 %s · %s".formatted(provider.providerName(), provider.status(), firstNonBlank(provider.lastError(), "오류 내용을 확인하세요.")),
                        null,
                        null,
                        -failureRate,
                        provider.lastCheckedAt()
                ));
                continue;
            }
            if (attempts >= 5 && failureRate > maxFailureRate) {
                alerts.add(new AlertSignalDto(
                        "data:provider-failure-rate:%s".formatted(provider.providerKey()),
                        "warning",
                        "시장 데이터 실패율 상승",
                        "%s 실패율 %.1f%%가 한도 %.1f%%를 넘었습니다.".formatted(provider.providerName(), failureRate, maxFailureRate),
                        null,
                        null,
                        -failureRate,
                        provider.lastCheckedAt()
                ));
            }
            if (provider.lastLatencyMs() != null && provider.lastLatencyMs() > maxLatencyMs) {
                alerts.add(new AlertSignalDto(
                        "data:provider-latency:%s".formatted(provider.providerKey()),
                        "warning",
                        "시장 데이터 지연",
                        "%s 응답시간 %dms가 한도 %.0fms를 넘었습니다.".formatted(provider.providerName(), provider.lastLatencyMs(), maxLatencyMs),
                        null,
                        null,
                        -provider.lastLatencyMs().doubleValue(),
                        provider.lastCheckedAt()
                ));
            }
        }
    }

    private Double portfolioStopRiskPercent(AssetPositionResponse position, BigDecimal portfolioValue) {
        if (!positive(portfolioValue) || !positive(position.currentPrice()) || !positive(position.stopLossPrice())) {
            return null;
        }
        if (position.stopLossPrice().compareTo(position.currentPrice()) >= 0) {
            return null;
        }
        BigDecimal quantity = defaultZero(position.quantity());
        BigDecimal loss = position.currentPrice().subtract(position.stopLossPrice()).multiply(quantity);
        return percent(loss, portfolioValue);
    }

    private String exposureLabel(String type) {
        return "theme".equals(type) ? "테마" : "통화";
    }

    private String positionDisplayName(AssetPositionResponse position) {
        return firstNonBlank(position.name(), position.symbol());
    }

    private List<PortfolioExposureDto> exposures(List<AssetPositionResponse> positions) {
        BigDecimal total = sumMoney(positions.stream().map(AssetPositionResponse::marketValue).toList());
        Map<String, ExposureAccumulator> byCurrency = new LinkedHashMap<>();
        for (AssetPositionResponse position : positions) {
            String key = firstNonBlank(position.currency(), "미확인");
            byCurrency.computeIfAbsent(key, ignored -> new ExposureAccumulator(key, "currency"))
                    .add(position.marketValue());
        }

        Map<String, ExposureAccumulator> byTheme = new LinkedHashMap<>();
        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            for (ThemeStockRecommendationDto item : readRecommendations(run)) {
                positions.stream()
                        .filter(position -> position.symbol().equalsIgnoreCase(item.symbol()))
                        .findFirst()
                        .ifPresent(position -> byTheme.computeIfAbsent(run.getThemeName(), ignored -> new ExposureAccumulator(run.getThemeName(), "theme"))
                                .add(position.marketValue()));
            }
        }

        List<PortfolioExposureDto> exposures = new ArrayList<>();
        byCurrency.values().stream().map(acc -> acc.toDto(total)).forEach(exposures::add);
        byTheme.values().stream().map(acc -> acc.toDto(total)).forEach(exposures::add);
        return exposures.stream()
                .sorted(Comparator.comparing(PortfolioExposureDto::percent, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(12)
                .toList();
    }

    private double riskScore(List<AssetPositionResponse> positions, List<AlertSignalDto> alerts) {
        double score = 0;
        for (AssetPositionResponse position : positions) {
            if (position.unrealizedProfitPercent() != null && position.unrealizedProfitPercent() < 0) {
                score += Math.min(25, Math.abs(position.unrealizedProfitPercent()));
            }
            if (position.stopLossGapPercent() != null && position.stopLossGapPercent() <= 5) {
                score += 12;
            }
        }
        score += alerts.stream().filter(alert -> "danger".equals(alert.severity())).count() * 8.0;
        return round(Math.min(100, score));
    }

    private List<ThemeNewsItemDto> readArticles(ThemeResearchRun run) {
        return readList(run.getArticlesJson(), ARTICLE_LIST_TYPE);
    }

    private List<ThemeStockRecommendationDto> readRecommendations(ThemeResearchRun run) {
        return readList(run.getRecommendationsJson(), RECOMMENDATION_LIST_TYPE);
    }

    private <T> List<T> readList(String json, TypeReference<List<T>> typeReference) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private Map<String, StockTarget> registeredTargets() {
        Map<String, StockTarget> registered = new LinkedHashMap<>();
        stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser())
                .forEach(target -> registered.put(symbolKey(target.getSymbol()), target));
        return registered;
    }

    private boolean matchesArticle(ThemeNewsItemDto article, StockTarget target) {
        String symbol = symbolKey(target.getSymbol());
        if (article.matchedSymbol() != null && symbol.equals(symbolKey(article.matchedSymbol()))) {
            return true;
        }
        if (article.affectedSymbols() != null && article.affectedSymbols().stream().anyMatch(item -> symbol.equals(symbolKey(item)))) {
            return true;
        }
        String name = target.getName() == null ? "" : target.getName().toUpperCase(Locale.ROOT);
        String text = "%s %s %s".formatted(
                nullToEmpty(article.title()),
                nullToEmpty(article.snippet()),
                nullToEmpty(article.source())
        ).toUpperCase(Locale.ROOT);
        return text.contains(symbol) || (!name.isBlank() && text.contains(name));
    }

    private PriceMove topMove(List<ThemeStockRecommendationDto> recommendations) {
        Map<String, BigDecimal> latestPrice = new LinkedHashMap<>();
        stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser()).forEach(target -> {
            if (target.getLastPrice() != null) {
                latestPrice.put(symbolKey(target.getSymbol()), target.getLastPrice());
            }
        });
        return recommendations.stream()
                .filter(item -> item.price() != null && positive(item.price()) && latestPrice.containsKey(symbolKey(item.symbol())))
                .map(item -> new PriceMove(item.symbol(), percent(latestPrice.get(symbolKey(item.symbol())).subtract(item.price()), item.price())))
                .max(Comparator.comparing(move -> nullToZero(move.returnPercent())))
                .orElse(new PriceMove(null, null));
    }

    private String tone(Double score, String label) {
        if (label != null && label.contains("호재") || score != null && score > 0.15) {
            return "positive";
        }
        if (label != null && label.contains("악재") || score != null && score < -0.15) {
            return "danger";
        }
        return "neutral";
    }

    private String shortLabel(String label, Double score) {
        if (label != null && !label.isBlank()) {
            return label;
        }
        if (score == null) {
            return "뉴스";
        }
        return score > 0.15 ? "호재" : score < -0.15 ? "악재" : "중립";
    }

    private String firstSymbol(ThemeNewsItemDto article) {
        if (article.affectedSymbols() != null && !article.affectedSymbols().isEmpty()) {
            return article.affectedSymbols().get(0);
        }
        return article.matchedSymbol();
    }

    private String articleKey(ThemeNewsItemDto article) {
        return firstNonBlank(article.url(), article.title()).replaceAll("\\s+", "-").toLowerCase(Locale.ROOT);
    }

    private int severityRank(String severity) {
        return switch (severity) {
            case "danger" -> 3;
            case "warning" -> 2;
            case "positive" -> 1;
            default -> 0;
        };
    }

    private BigDecimal sumMoney(List<BigDecimal> values) {
        return values.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private Double percent(BigDecimal value, BigDecimal base) {
        if (!positive(base)) {
            return null;
        }
        return round(value.divide(base, 8, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100)).doubleValue());
    }

    private Double average(List<Double> values) {
        return values.stream()
                .filter(value -> value != null && !value.isNaN() && !value.isInfinite())
                .mapToDouble(Double::doubleValue)
                .average()
                .stream()
                .map(this::round)
                .boxed()
                .findFirst()
                .orElse(null);
    }

    private Double round(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return null;
        }
        return Math.round(value * 10000.0) / 10000.0;
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private double nullToZero(Double value) {
        return value == null || value.isNaN() || value.isInfinite() ? 0 : value;
    }

    private double confidence(Double value) {
        double parsed = nullToZero(value);
        return Math.max(0, Math.min(1, parsed));
    }

    private double settingDouble(String key, double fallback, double min, double max) {
        double parsed = settings.value(key)
                .map(value -> parseDouble(value, fallback))
                .orElse(fallback);
        return Math.max(min, Math.min(max, parsed));
    }

    private double parseDouble(String value, double fallback) {
        try {
            return Double.parseDouble(value.trim());
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private int nullToDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private String symbolKey(String symbol) {
        return symbol == null ? "" : symbol.trim().toUpperCase(Locale.ROOT);
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record PriceMove(String symbol, Double returnPercent) {
    }

    private record MoveStats(double threshold, double minimum) {
        private boolean isShock(Double changePercent) {
            return changePercent != null
                    && !changePercent.isNaN()
                    && !changePercent.isInfinite()
                    && Math.abs(changePercent) >= triggerThreshold(changePercent);
        }

        private double triggerThreshold(Double changePercent) {
            if (changePercent != null
                    && !changePercent.isNaN()
                    && !changePercent.isInfinite()
                    && changePercent < 0) {
                return minimum;
            }
            return threshold;
        }
    }

    private record SignalTone(String severity, String direction, String title) {
    }

    private static final class CandidateAccumulator {
        private final String symbol;
        private String name;
        private String themeName;
        private boolean registered;
        private int detections;
        private double relevanceSum;
        private Double bestSignalScore;
        private Integer bestRecommendationLevel;
        private String recommendationAction;
        private String reason;
        private Instant firstSeenAt;
        private Instant lastSeenAt;

        private CandidateAccumulator(String symbol, String name, String themeName, boolean registered) {
            this.symbol = symbol;
            this.name = name;
            this.themeName = themeName;
            this.registered = registered;
        }

        private void add(ThemeStockRecommendationDto item, ThemeResearchRun run) {
            detections += 1;
            name = firstValue(name, item.name());
            themeName = firstValue(themeName, run.getThemeName());
            registered = registered || item.registered();
            relevanceSum += item.themeRelevanceScore() == null ? 0 : item.themeRelevanceScore();
            if (bestSignalScore == null || Math.abs(nullToZero(item.signalScore())) > Math.abs(bestSignalScore)) {
                bestSignalScore = item.signalScore();
                bestRecommendationLevel = item.recommendationLevel();
                recommendationAction = item.recommendationAction();
                reason = firstValue(item.reason(), item.catalyst());
            }
            Instant createdAt = run.getCreatedAt();
            if (firstSeenAt == null || createdAt.isBefore(firstSeenAt)) {
                firstSeenAt = createdAt;
            }
            if (lastSeenAt == null || createdAt.isAfter(lastSeenAt)) {
                lastSeenAt = createdAt;
            }
        }

        private void fillName(String value) {
            name = firstValue(name, value);
        }

        private CandidateInsightDto toDto() {
            return new CandidateInsightDto(
                    symbol,
                    name,
                    themeName,
                    registered,
                    detections,
                    detections == 0 ? null : Math.round((relevanceSum / detections) * 10000.0) / 10000.0,
                    bestSignalScore,
                    bestRecommendationLevel,
                    recommendationAction,
                    reason,
                    firstSeenAt,
                    lastSeenAt
            );
        }

        private static String firstValue(String first, String second) {
            return first == null || first.isBlank() ? second : first;
        }

        private double nullToZero(Double value) {
            return value == null || value.isNaN() || value.isInfinite() ? 0 : value;
        }
    }

    private final class ExposureAccumulator {
        private final String name;
        private final String type;
        private BigDecimal value = BigDecimal.ZERO;
        private int count;

        private ExposureAccumulator(String name, String type) {
            this.name = name;
            this.type = type;
        }

        private void add(BigDecimal amount) {
            if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
                return;
            }
            value = value.add(amount);
            count += 1;
        }

        private PortfolioExposureDto toDto(BigDecimal total) {
            return new PortfolioExposureDto(
                    name,
                    type,
                    round(value.doubleValue()),
                    positive(total) ? percent(value, total) : null,
                    count
            );
        }
    }
}
