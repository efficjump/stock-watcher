package com.stockwatcher.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.AnalysisRun;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.AnalysisResponse;
import com.stockwatcher.dto.AssetPositionInsightDto;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.TradePlanDto;
import com.stockwatcher.repository.AnalysisRunRepository;
import com.stockwatcher.repository.StockIndicatorSettingRepository;
import com.stockwatcher.repository.StockTargetRepository;
import jakarta.transaction.Transactional;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
public class AnalysisService {
    private final StockTargetService stockTargetService;
    private final StockTargetRepository stockTargetRepository;
    private final StockIndicatorSettingRepository settingRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final MarketDataService marketDataService;
    private final IndicatorCalculatorService calculatorService;
    private final TradePlanService tradePlanService;
    private final AssetPositionService assetPositionService;
    private final AiClientService aiClientService;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    public AnalysisService(
            StockTargetService stockTargetService,
            StockTargetRepository stockTargetRepository,
            StockIndicatorSettingRepository settingRepository,
            AnalysisRunRepository analysisRunRepository,
            MarketDataService marketDataService,
            IndicatorCalculatorService calculatorService,
            TradePlanService tradePlanService,
            AssetPositionService assetPositionService,
            AiClientService aiClientService,
            DtoMapper mapper,
            ObjectMapper objectMapper,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.stockTargetService = stockTargetService;
        this.stockTargetRepository = stockTargetRepository;
        this.settingRepository = settingRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.marketDataService = marketDataService;
        this.calculatorService = calculatorService;
        this.tradePlanService = tradePlanService;
        this.assetPositionService = assetPositionService;
        this.aiClientService = aiClientService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public AnalysisResponse analyze(Long targetId, boolean includeAi) {
        return analyze(targetId, includeAi, null, null);
    }

    @Transactional
    public AnalysisResponse analyze(Long targetId, boolean includeAi, String range, String interval) {
        StockTarget target = stockTargetService.getEntity(targetId);
        stockTargetService.createMissingIndicatorSettings(target);

        String resolvedRange = firstNonBlank(range, target.getChartRange());
        String resolvedInterval = firstNonBlank(interval, target.getChartInterval());
        MarketSeries series = marketDataService.fetchSeries(target.getSymbol(), resolvedRange, resolvedInterval);
        List<StockIndicatorSetting> settings = settingRepository.findByStockTargetAndEnabledTrueOrderByIndicatorDefinition_NameAsc(target);
        RecommendationResult result = calculatorService.analyze(series, settings);

        BigDecimal price = resolvePrice(series);
        TradePlanDto tradePlan = tradePlanService.build(price, series.candles(), result);
        AssetPositionInsightDto assetInsight = assetPositionService.insight(target, price, tradePlan, result);
        Double changePercent = changePercent(series);
        String aiInsight = includeAi ? aiClientService.explainAnalysis(target, series.candles(), result, assetInsight) : null;

        AnalysisRun run = new AnalysisRun();
        run.setStockTarget(target);
        run.setPrice(price);
        run.setChangePercent(changePercent);
        run.setRecommendationLevel(result.level());
        run.setRecommendationAction(result.action());
        run.setSignalScore(result.signalScore());
        run.setConfidence(result.confidence());
        run.setSummary(result.summary());
        run.setAiInsight(aiInsight);
        run.setChartRange(resolvedRange);
        run.setChartInterval(resolvedInterval);
        run.setIndicatorResultsJson(writeJson(result.indicators()));
        run.setTradePlanJson(writeJson(tradePlan));
        AnalysisRun saved = analysisRunRepository.save(run);

        target.setExchangeName(firstNonBlank(target.getExchangeName(), series.exchangeName()));
        target.setCurrency(firstNonBlank(target.getCurrency(), series.currency()));
        target.setLastPrice(price);
        target.setLastChangePercent(changePercent);
        target.setLastRecommendationLevel(result.level());
        target.setLastRecommendationAction(result.action().name());
        target.setLastAnalyzedAt(Instant.now());
        stockTargetRepository.save(target);

        AnalysisResponse response = mapper.analysis(saved, target, result.indicators(), tradePlan, assetInsight);
        messagingTemplate.convertAndSend("/topic/stocks/" + target.getId(), response);
        if (target.getOwner() != null) {
            messagingTemplate.convertAndSend("/topic/users/" + target.getOwner().getId() + "/overview", response);
            messagingTemplate.convertAndSend("/topic/users/" + target.getOwner().getId() + "/stocks/" + target.getId(), response);
        }
        return response;
    }

    @Transactional
    public List<AnalysisResponse> history(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        return analysisRunRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target).stream()
                .map(mapper::analysis)
                .toList();
    }

    public List<CandleDto> candles(Long targetId, String range, String interval) {
        StockTarget target = stockTargetService.getEntity(targetId);
        String resolvedRange = range == null || range.isBlank() ? target.getChartRange() : range;
        String resolvedInterval = interval == null || interval.isBlank() ? target.getChartInterval() : interval;
        return marketDataService.fetchSeries(target.getSymbol(), resolvedRange, resolvedInterval).candles();
    }

    private BigDecimal resolvePrice(MarketSeries series) {
        if (series.regularMarketPrice() != null) {
            return series.regularMarketPrice();
        }
        return BigDecimal.valueOf(series.candles().get(series.candles().size() - 1).close());
    }

    private Double changePercent(MarketSeries series) {
        if (series.regularMarketChangePercent() != null
                && !series.regularMarketChangePercent().isNaN()
                && !series.regularMarketChangePercent().isInfinite()) {
            return Math.round(series.regularMarketChangePercent() * 10000.0) / 10000.0;
        }
        if (series.regularMarketPrice() != null
                && series.previousClose() != null
                && series.previousClose().compareTo(BigDecimal.ZERO) > 0) {
            return Math.round(
                    series.regularMarketPrice()
                            .subtract(series.previousClose())
                            .divide(series.previousClose(), 8, java.math.RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .doubleValue() * 10000.0
            ) / 10000.0;
        }
        List<CandleDto> candles = series.candles();
        if (candles.size() < 2) {
            return null;
        }
        double latest = candles.get(candles.size() - 1).close();
        double previous = candles.get(candles.size() - 2).close();
        if (previous == 0) {
            return null;
        }
        return Math.round(((latest - previous) / previous) * 10000_00.0) / 10000.0;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return "[]";
        }
    }

    private String firstNonBlank(String current, String next) {
        return current == null || current.isBlank() ? next : current;
    }
}
