package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.AnalysisRun;
import com.stockwatcher.domain.BacktestRun;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.SystemSetting;
import com.stockwatcher.domain.ThemeResearchRun;
import com.stockwatcher.domain.ThemeWatch;
import com.stockwatcher.dto.AnalysisResponse;
import com.stockwatcher.dto.AssetPositionInsightDto;
import com.stockwatcher.dto.BacktestResponse;
import com.stockwatcher.dto.BacktestWalkForwardWindowDto;
import com.stockwatcher.dto.IndicatorDefinitionResponse;
import com.stockwatcher.dto.IndicatorMetricDto;
import com.stockwatcher.dto.IndicatorSettingResponse;
import com.stockwatcher.dto.IndicatorSignalDto;
import com.stockwatcher.dto.StockTargetResponse;
import com.stockwatcher.dto.SystemSettingResponse;
import com.stockwatcher.dto.ThemeNewsItemDto;
import com.stockwatcher.dto.ThemeResearchRunResponse;
import com.stockwatcher.dto.ThemeStockRecommendationDto;
import com.stockwatcher.dto.ThemeWatchResponse;
import com.stockwatcher.dto.TradePlanDto;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DtoMapper {
    private static final TypeReference<List<IndicatorMetricDto>> METRIC_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<BacktestWalkForwardWindowDto>> WALK_FORWARD_WINDOW_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<IndicatorSignal>> SIGNAL_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ThemeNewsItemDto>> THEME_NEWS_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ThemeStockRecommendationDto>> THEME_RECOMMENDATION_LIST_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public DtoMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public StockTargetResponse stockTarget(StockTarget target) {
        return new StockTargetResponse(
                target.getId(),
                target.getSymbol(),
                target.getName(),
                target.getExchangeName(),
                target.getCurrency(),
                target.isActive(),
                target.getRefreshIntervalSeconds(),
                target.getChartRange(),
                target.getChartInterval(),
                target.getNote(),
                target.getLastPrice(),
                target.getLastChangePercent(),
                target.getLastRecommendationLevel(),
                target.getLastRecommendationAction(),
                target.getLastAnalyzedAt(),
                target.getCreatedAt(),
                target.getUpdatedAt()
        );
    }

    public IndicatorDefinitionResponse indicatorDefinition(IndicatorDefinition definition) {
        return new IndicatorDefinitionResponse(
                definition.getId(),
                definition.getCode(),
                definition.getName(),
                definition.getCategory(),
                definition.getDescription(),
                definition.getDefaultParamsJson(),
                definition.isEnabled(),
                definition.getCreatedAt(),
                definition.getUpdatedAt()
        );
    }

    public IndicatorSettingResponse indicatorSetting(StockIndicatorSetting setting) {
        IndicatorDefinition definition = setting.getIndicatorDefinition();
        return new IndicatorSettingResponse(
                setting.getId(),
                definition.getId(),
                definition.getCode(),
                definition.getName(),
                definition.getCategory(),
                definition.getDescription(),
                setting.isEnabled(),
                setting.getWeight(),
                setting.getParamsJson(),
                definition.getDefaultParamsJson(),
                setting.getCreatedAt(),
                setting.getUpdatedAt()
        );
    }

    public IndicatorSignalDto indicatorSignal(IndicatorSignal signal) {
        return new IndicatorSignalDto(
                signal.code(),
                signal.name(),
                signal.recommendation(),
                signal.value(),
                signal.score(),
                signal.confidence(),
                signal.explanation()
        );
    }

    public AnalysisResponse analysis(AnalysisRun run, StockTarget target, List<IndicatorSignal> signals) {
        return analysis(run, target, signals, readTradePlan(run.getTradePlanJson()));
    }

    public AnalysisResponse analysis(
            AnalysisRun run,
            StockTarget target,
            List<IndicatorSignal> signals,
            TradePlanDto tradePlan
    ) {
        return analysis(run, target, signals, tradePlan, null);
    }

    public AnalysisResponse analysis(
            AnalysisRun run,
            StockTarget target,
            List<IndicatorSignal> signals,
            TradePlanDto tradePlan,
            AssetPositionInsightDto assetInsight
    ) {
        return new AnalysisResponse(
                target.getId(),
                target.getSymbol(),
                run.getPrice(),
                run.getChangePercent(),
                run.getRecommendationLevel(),
                run.getRecommendationAction() == null ? null : run.getRecommendationAction().name(),
                run.getSignalScore(),
                run.getConfidence(),
                run.getSummary(),
                tradePlan,
                assetInsight,
                run.getAiInsight(),
                run.getChartRange(),
                run.getChartInterval(),
                run.getCreatedAt(),
                signals.stream().map(this::indicatorSignal).toList()
        );
    }

    public AnalysisResponse analysis(AnalysisRun run) {
        return analysis(run, run.getStockTarget(), readSignals(run.getIndicatorResultsJson()));
    }

    public BacktestResponse backtest(BacktestRun run) {
        List<IndicatorMetricDto> metrics = readMetrics(run.getIndicatorMetricsJson());
        List<BacktestWalkForwardWindowDto> walkForwardWindows = readList(run.getWalkForwardWindowsJson(), WALK_FORWARD_WINDOW_LIST_TYPE);
        IndicatorMetricDto best = metrics.stream()
                .filter(metric -> metric.code() != null && metric.code().equals(run.getBestIndicatorCode()))
                .findFirst()
                .orElse(null);
        double profitAmount = nullToZero(run.getFinalCapital()) - nullToZero(run.getStartingCapital());
        return new BacktestResponse(
                run.getId(),
                run.getStockTarget().getId(),
                run.getStockTarget().getSymbol(),
                run.getTrainStart(),
                run.getTrainEnd(),
                run.getTestStart(),
                run.getTestEnd(),
                run.getStartingCapital(),
                run.getFinalCapital(),
                round(profitAmount),
                run.getReturnPercent(),
                run.getBenchmarkSymbol(),
                run.getBenchmarkReturnPercent(),
                run.getExcessReturnPercent(),
                run.getMaxDrawdownPercent(),
                run.getSharpeRatio(),
                run.getTradeCostAmount(),
                run.getWalkForwardScore(),
                run.getWinRate(),
                run.getTrades(),
                run.getBestIndicatorCode(),
                best == null ? null : best.name(),
                run.getBestIndicatorAccuracy(),
                best == null ? null : best.effectivenessScore(),
                resultSummary(run, profitAmount, best),
                run.getAiRecommendation(),
                run.getCreatedAt(),
                metrics,
                walkForwardWindows
        );
    }

    public SystemSettingResponse systemSetting(SystemSetting setting) {
        return new SystemSettingResponse(
                setting.getKey(),
                setting.getValue(),
                setting.getDescription(),
                setting.getCreatedAt(),
                setting.getUpdatedAt()
        );
    }

    public ThemeWatchResponse themeWatch(ThemeWatch theme) {
        return new ThemeWatchResponse(
                theme.getId(),
                theme.getName(),
                theme.getQuery(),
                theme.isEnabled(),
                theme.getRefreshIntervalSeconds(),
                theme.getMaxRecommendations(),
                theme.getLastSummary(),
                theme.getLastSentimentScore(),
                theme.getLastOpportunityScore(),
                theme.getLastRecommendationCount(),
                theme.getLastCollectedAt(),
                theme.getCreatedAt(),
                theme.getUpdatedAt()
        );
    }

    public ThemeResearchRunResponse themeRun(ThemeResearchRun run) {
        return new ThemeResearchRunResponse(
                run.getId(),
                run.getThemeWatch().getId(),
                run.getThemeName(),
                run.getQuery(),
                run.getSummary(),
                run.getSentimentScore(),
                run.getOpportunityScore(),
                readList(run.getKeyDriversJson(), STRING_LIST_TYPE),
                readList(run.getRisksJson(), STRING_LIST_TYPE),
                readList(run.getArticlesJson(), THEME_NEWS_LIST_TYPE),
                readList(run.getRecommendationsJson(), THEME_RECOMMENDATION_LIST_TYPE),
                run.getCreatedAt()
        );
    }

    private List<IndicatorMetricDto> readMetrics(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, METRIC_LIST_TYPE);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private List<IndicatorSignal> readSignals(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, SIGNAL_LIST_TYPE);
        } catch (Exception ignored) {
            return List.of();
        }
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

    private TradePlanDto readTradePlan(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, TradePlanDto.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String resultSummary(BacktestRun run, double profitAmount, IndicatorMetricDto best) {
        String direction = profitAmount >= 0 ? "수익" : "손실";
        String bestText = best == null ? "유효 지표 없음" : "%s 유효성 %.1f%%".formatted(best.name(), nullToZero(best.effectivenessScore()) * 100);
        return "테스트 기간 결과는 %s %.0f, 수익률 %.2f%%, 거래 %d회입니다. 가장 유효한 도구는 %s입니다."
                .formatted(direction, Math.abs(profitAmount), nullToZero(run.getReturnPercent()), run.getTrades() == null ? 0 : run.getTrades(), bestText);
    }

    private double nullToZero(Double value) {
        return value == null ? 0 : value;
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
