package com.stockwatcher.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.BacktestRun;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.BacktestRequest;
import com.stockwatcher.dto.BacktestResponse;
import com.stockwatcher.dto.BacktestWalkForwardWindowDto;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.IndicatorMetricDto;
import com.stockwatcher.repository.BacktestRunRepository;
import com.stockwatcher.repository.StockIndicatorSettingRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class BacktestService {
    private final StockTargetService stockTargetService;
    private final StockIndicatorSettingRepository settingRepository;
    private final BacktestRunRepository backtestRunRepository;
    private final MarketDataService marketDataService;
    private final IndicatorCalculatorService calculatorService;
    private final RecommendationThresholdService thresholdService;
    private final SystemSettingService systemSettings;
    private final AiClientService aiClientService;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;

    public BacktestService(
            StockTargetService stockTargetService,
            StockIndicatorSettingRepository settingRepository,
            BacktestRunRepository backtestRunRepository,
            MarketDataService marketDataService,
            IndicatorCalculatorService calculatorService,
            RecommendationThresholdService thresholdService,
            SystemSettingService systemSettings,
            AiClientService aiClientService,
            DtoMapper mapper,
            ObjectMapper objectMapper
    ) {
        this.stockTargetService = stockTargetService;
        this.settingRepository = settingRepository;
        this.backtestRunRepository = backtestRunRepository;
        this.marketDataService = marketDataService;
        this.calculatorService = calculatorService;
        this.thresholdService = thresholdService;
        this.systemSettings = systemSettings;
        this.aiClientService = aiClientService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BacktestResponse run(Long targetId, BacktestRequest request) {
        validate(request);
        StockTarget target = stockTargetService.getEntity(targetId);
        stockTargetService.createMissingIndicatorSettings(target);
        List<StockIndicatorSetting> indicatorSettings = settingRepository.findByStockTargetAndEnabledTrueOrderByIndicatorDefinition_NameAsc(target);
        List<CandleDto> candles = marketDataService.fetchSeries(target.getSymbol(), "max", "1d").candles().stream()
                .sorted(Comparator.comparing(CandleDto::time))
                .toList();
        RecommendationThresholds thresholds = thresholdService.current();
        FeeModel feeModel = feeModel(request);
        String benchmarkSymbol = benchmarkSymbol(request, target);
        List<CandleDto> benchmarkCandles = benchmarkCandles(benchmarkSymbol, target, candles);

        List<IndicatorMetricDto> metrics = indicatorSettings.stream()
                .map(setting -> metric(candles, setting, request, thresholds))
                .toList();

        double startingCapital = request.startingCapital() == null ? doubleSetting("backtest.defaultStartingCapital", 10_000_000.0, 1.0, Double.MAX_VALUE) : request.startingCapital();
        StrategyResult strategy = simulateStrategy(candles, indicatorSettings, request.testStart(), request.testEnd(), startingCapital, thresholds, feeModel);
        Double benchmarkReturn = buyHoldReturn(benchmarkCandles, request.testStart(), request.testEnd());
        Double excessReturn = benchmarkReturn == null ? null : round(strategy.returnPercent() - benchmarkReturn);
        WalkForwardResult walkForward = walkForward(candles, benchmarkCandles, indicatorSettings, request, thresholds, feeModel, startingCapital);
        IndicatorMetricDto best = metrics.stream()
                .filter(metric -> metric.effectivenessScore() != null)
                .max(Comparator
                        .comparing(IndicatorMetricDto::effectivenessScore)
                        .thenComparing(metric -> nullToZero(metric.testAccuracy()))
                        .thenComparing(IndicatorMetricDto::testSignals))
                .orElse(null);

        String strategySummary = "starting=%.2f final=%.2f return=%.2f%% benchmark=%.2f%% excess=%.2f%% mdd=%.2f%% sharpe=%s cost=%.2f winRate=%.2f trades=%d walkForward=%.2f".formatted(
                strategy.startingCapital(),
                strategy.finalCapital(),
                strategy.returnPercent(),
                nullToZero(benchmarkReturn),
                nullToZero(excessReturn),
                nullToZero(strategy.maxDrawdownPercent()),
                strategy.sharpeRatio() == null ? "-" : "%.2f".formatted(strategy.sharpeRatio()),
                strategy.tradeCostAmount(),
                strategy.winRate(),
                strategy.trades(),
                nullToZero(walkForward.score())
        );
        String aiRecommendation = Boolean.TRUE.equals(request.includeAi())
                ? aiClientService.recommendBacktest(target, metrics, strategySummary)
                : null;

        BacktestRun run = new BacktestRun();
        run.setStockTarget(target);
        run.setTrainStart(request.trainStart());
        run.setTrainEnd(request.trainEnd());
        run.setTestStart(request.testStart());
        run.setTestEnd(request.testEnd());
        run.setStartingCapital(strategy.startingCapital());
        run.setFinalCapital(strategy.finalCapital());
        run.setReturnPercent(strategy.returnPercent());
        run.setBenchmarkSymbol(benchmarkSymbol);
        run.setBenchmarkReturnPercent(benchmarkReturn);
        run.setExcessReturnPercent(excessReturn);
        run.setMaxDrawdownPercent(strategy.maxDrawdownPercent());
        run.setSharpeRatio(strategy.sharpeRatio());
        run.setTradeCostAmount(strategy.tradeCostAmount());
        run.setWalkForwardScore(walkForward.score());
        run.setWinRate(strategy.winRate());
        run.setTrades(strategy.trades());
        run.setBestIndicatorCode(best == null ? null : best.code());
        run.setBestIndicatorAccuracy(best == null ? null : best.testAccuracy());
        run.setIndicatorMetricsJson(writeJson(metrics));
        run.setWalkForwardWindowsJson(writeJson(walkForward.windows()));
        run.setAiRecommendation(aiRecommendation);

        return mapper.backtest(backtestRunRepository.save(run));
    }

    @Transactional
    public List<BacktestResponse> history(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        return backtestRunRepository.findTop20ByStockTargetOrderByCreatedAtDesc(target).stream()
                .map(mapper::backtest)
                .toList();
    }

    private IndicatorMetricDto metric(
            List<CandleDto> candles,
            StockIndicatorSetting setting,
            BacktestRequest request,
            RecommendationThresholds thresholds
    ) {
        Evaluation train = evaluate(candles, List.of(setting), request.trainStart(), request.trainEnd(), thresholds);
        Evaluation test = evaluate(candles, List.of(setting), request.testStart(), request.testEnd(), thresholds);
        Double stability = stability(train.accuracy(), test.accuracy());
        Double effectiveness = effectiveness(test.accuracy(), stability, test.signals());
        return new IndicatorMetricDto(
                setting.getIndicatorDefinition().getCode(),
                setting.getIndicatorDefinition().getName(),
                train.accuracy(),
                test.accuracy(),
                train.signals(),
                test.signals(),
                test.averageScore(),
                stability,
                effectiveness,
                verdict(effectiveness, test.signals())
        );
    }

    private Evaluation evaluate(
            List<CandleDto> candles,
            List<StockIndicatorSetting> settings,
            LocalDate start,
            LocalDate end,
            RecommendationThresholds thresholds
    ) {
        int correct = 0;
        int signals = 0;
        double scoreSum = 0;

        for (int i = 30; i < candles.size() - 1; i++) {
            LocalDate date = localDate(candles.get(i));
            if (date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            RecommendationResult result = calculatorService.analyze(candles.subList(0, i + 1), settings);
            double score = result.signalScore();
            if (!thresholds.isTradeSignal(score)) {
                continue;
            }
            boolean predictedUp = score > 0;
            boolean actualUp = candles.get(i + 1).close() > candles.get(i).close();
            if (predictedUp == actualUp) {
                correct++;
            }
            signals++;
            scoreSum += score;
        }

        Double accuracy = signals == 0 ? null : round(correct / (double) signals);
        Double averageScore = signals == 0 ? null : round(scoreSum / signals);
        return new Evaluation(accuracy, signals, averageScore);
    }

    private StrategyResult simulateStrategy(
            List<CandleDto> candles,
            List<StockIndicatorSetting> settings,
            LocalDate start,
            LocalDate end,
            double starting,
            RecommendationThresholds thresholds,
            FeeModel feeModel
    ) {
        double cash = starting;
        double shares = 0;
        double entryPrice = 0;
        int trades = 0;
        int closedTrades = 0;
        int wins = 0;
        double lastTestClose = 0;
        double tradeCost = 0;
        List<EquityPoint> equityCurve = new ArrayList<>();

        for (int i = 30; i < candles.size(); i++) {
            LocalDate date = localDate(candles.get(i));
            if (date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            double price = candles.get(i).close();
            lastTestClose = price;
            RecommendationResult result = calculatorService.analyze(candles.subList(0, i + 1), settings);
            if (result.signalScore() >= thresholds.buy() && shares == 0 && cash > 0) {
                double executionPrice = price * (1 + feeModel.slippageRate());
                shares = cash / (executionPrice * (1 + feeModel.feeRate()));
                double notional = shares * executionPrice;
                double fee = notional * feeModel.feeRate();
                double slippage = shares * Math.max(0, executionPrice - price);
                cash = Math.max(0, cash - notional - fee);
                entryPrice = executionPrice;
                tradeCost += fee + slippage;
                trades++;
            } else if (result.signalScore() <= thresholds.sell() && shares > 0) {
                double executionPrice = price * (1 - feeModel.slippageRate());
                double gross = shares * executionPrice;
                double fee = gross * feeModel.feeRate();
                double slippage = shares * Math.max(0, price - executionPrice);
                cash = Math.max(0, gross - fee);
                shares = 0;
                tradeCost += fee + slippage;
                trades++;
                closedTrades++;
                if (executionPrice > entryPrice) {
                    wins++;
                }
            }
            equityCurve.add(new EquityPoint(date, cash + shares * price));
        }

        double finalCapital = cash + shares * lastTestClose;
        double returnPercent = starting == 0 ? 0 : ((finalCapital - starting) / starting) * 100;
        double winRate = closedTrades == 0 ? 0 : wins / (double) closedTrades;
        return new StrategyResult(
                round(starting),
                round(finalCapital),
                round(returnPercent),
                maxDrawdown(equityCurve),
                sharpeRatio(equityCurve),
                round(tradeCost),
                round(winRate),
                trades,
                equityCurve
        );
    }

    private FeeModel feeModel(BacktestRequest request) {
        double feeRatePercent = request.feeRatePercent() == null
                ? doubleSetting("backtest.feeRatePercent", 0.0, 0.0, 10.0)
                : clamp(request.feeRatePercent(), 0.0, 10.0);
        double slippageRatePercent = request.slippageRatePercent() == null
                ? doubleSetting("backtest.slippageRatePercent", 0.0, 0.0, 10.0)
                : clamp(request.slippageRatePercent(), 0.0, 10.0);
        return new FeeModel(feeRatePercent / 100.0, slippageRatePercent / 100.0);
    }

    private String benchmarkSymbol(BacktestRequest request, StockTarget target) {
        String requested = firstNonBlank(request.benchmarkSymbol(), systemSettings.value("backtest.benchmarkSymbol", ""));
        return requested == null || requested.isBlank() ? target.getSymbol() : requested.trim().toUpperCase(Locale.ROOT);
    }

    private List<CandleDto> benchmarkCandles(String benchmarkSymbol, StockTarget target, List<CandleDto> targetCandles) {
        if (benchmarkSymbol == null || benchmarkSymbol.isBlank() || benchmarkSymbol.equalsIgnoreCase(target.getSymbol())) {
            return targetCandles;
        }
        try {
            return marketDataService.fetchSeries(benchmarkSymbol, "max", "1d").candles().stream()
                    .sorted(Comparator.comparing(CandleDto::time))
                    .toList();
        } catch (RuntimeException ignored) {
            return targetCandles;
        }
    }

    private Double buyHoldReturn(List<CandleDto> candles, LocalDate start, LocalDate end) {
        CandleDto first = null;
        CandleDto last = null;
        for (CandleDto candle : candles) {
            LocalDate date = localDate(candle);
            if (date.isBefore(start) || date.isAfter(end)) {
                continue;
            }
            if (first == null) {
                first = candle;
            }
            last = candle;
        }
        if (first == null || last == null || first.close() == null || first.close() == 0) {
            return null;
        }
        return round(((last.close() - first.close()) / first.close()) * 100.0);
    }

    private WalkForwardResult walkForward(
            List<CandleDto> candles,
            List<CandleDto> benchmarkCandles,
            List<StockIndicatorSetting> settings,
            BacktestRequest request,
            RecommendationThresholds thresholds,
            FeeModel feeModel,
            double startingCapital
    ) {
        List<CandleDto> testCandles = candles.stream()
                .filter(candle -> {
                    LocalDate date = localDate(candle);
                    return !date.isBefore(request.testStart()) && !date.isAfter(request.testEnd());
                })
                .toList();
        if (testCandles.size() < 20) {
            return new WalkForwardResult(null, List.of());
        }

        int configuredWindows = intSetting("backtest.walkForwardWindows", 4, 1, 12);
        int windowSize = Math.max(10, (int) Math.ceil(testCandles.size() / (double) configuredWindows));
        List<BacktestWalkForwardWindowDto> windows = new ArrayList<>();
        for (int startIndex = 0; startIndex < testCandles.size(); startIndex += windowSize) {
            int endIndex = Math.min(testCandles.size() - 1, startIndex + windowSize - 1);
            LocalDate start = localDate(testCandles.get(startIndex));
            LocalDate end = localDate(testCandles.get(endIndex));
            if (ChronoUnit.DAYS.between(start, end) < 3) {
                continue;
            }
            StrategyResult strategy = simulateStrategy(candles, settings, start, end, startingCapital, thresholds, feeModel);
            Double benchmarkReturn = buyHoldReturn(benchmarkCandles, start, end);
            Double excess = benchmarkReturn == null ? null : round(strategy.returnPercent() - benchmarkReturn);
            windows.add(new BacktestWalkForwardWindowDto(
                    start,
                    end,
                    strategy.returnPercent(),
                    benchmarkReturn,
                    excess,
                    strategy.maxDrawdownPercent(),
                    strategy.trades()
            ));
        }
        return new WalkForwardResult(walkForwardScore(windows), windows);
    }

    private Double walkForwardScore(List<BacktestWalkForwardWindowDto> windows) {
        if (windows.isEmpty()) {
            return null;
        }
        double profitableRate = windows.stream()
                .filter(window -> nullToZero(window.returnPercent()) > 0)
                .count() / (double) windows.size();
        double averageExcess = windows.stream()
                .map(BacktestWalkForwardWindowDto::excessReturnPercent)
                .filter(value -> value != null && !value.isNaN() && !value.isInfinite())
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0);
        double excessScale = doubleSetting("backtest.walkForwardExcessScalePercent", 20.0, 1.0, 200.0);
        double normalizedExcess = clamp((averageExcess + excessScale / 2.0) / excessScale, 0, 1);
        double drawdownControl = windows.stream()
                .map(BacktestWalkForwardWindowDto::maxDrawdownPercent)
                .filter(value -> value != null && !value.isNaN() && !value.isInfinite())
                .mapToDouble(value -> clamp(1 - Math.abs(value) / 100.0, 0, 1))
                .average()
                .orElse(0.5);
        return round((profitableRate * 0.45) + (normalizedExcess * 0.35) + (drawdownControl * 0.20));
    }

    private Double maxDrawdown(List<EquityPoint> equityCurve) {
        if (equityCurve.isEmpty()) {
            return null;
        }
        double peak = equityCurve.get(0).equity();
        double maxDrawdown = 0;
        for (EquityPoint point : equityCurve) {
            peak = Math.max(peak, point.equity());
            if (peak > 0) {
                maxDrawdown = Math.min(maxDrawdown, ((point.equity() - peak) / peak) * 100.0);
            }
        }
        return round(maxDrawdown);
    }

    private Double sharpeRatio(List<EquityPoint> equityCurve) {
        if (equityCurve.size() < 3) {
            return null;
        }
        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < equityCurve.size(); i++) {
            double previous = equityCurve.get(i - 1).equity();
            double current = equityCurve.get(i).equity();
            if (previous > 0) {
                returns.add((current - previous) / previous);
            }
        }
        if (returns.size() < 2) {
            return null;
        }
        double average = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double variance = returns.stream()
                .mapToDouble(value -> Math.pow(value - average, 2))
                .average()
                .orElse(0);
        double deviation = Math.sqrt(variance);
        if (deviation == 0) {
            return null;
        }
        return round((average / deviation) * Math.sqrt(252));
    }

    private void validate(BacktestRequest request) {
        if (request.trainEnd().isBefore(request.trainStart())) {
            throw new IllegalArgumentException("학습 종료일은 학습 시작일 이후여야 합니다.");
        }
        if (request.testEnd().isBefore(request.testStart())) {
            throw new IllegalArgumentException("테스트 종료일은 테스트 시작일 이후여야 합니다.");
        }
        if (!request.testStart().isAfter(request.trainEnd())) {
            throw new IllegalArgumentException("테스트 기간은 학습 기간 이후여야 합니다.");
        }
    }

    private LocalDate localDate(CandleDto candle) {
        return candle.time().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return "[]";
        }
    }

    private Double stability(Double trainAccuracy, Double testAccuracy) {
        if (trainAccuracy == null || testAccuracy == null) {
            return null;
        }
        return round(Math.max(0, 1 - Math.abs(trainAccuracy - testAccuracy)));
    }

    private Double effectiveness(Double testAccuracy, Double stability, int testSignals) {
        if (testAccuracy == null || testSignals == 0) {
            return null;
        }
        double sampleScore = 1 - Math.exp(-testSignals / 12.0);
        double stabilityScore = stability == null ? 0.35 : stability;
        return round((testAccuracy * 0.55) + (stabilityScore * 0.25) + (sampleScore * 0.20));
    }

    private String verdict(Double effectiveness, int testSignals) {
        if (effectiveness == null || testSignals < 3) {
            return "데이터 부족";
        }
        if (effectiveness >= 0.72) {
            return "핵심 도구";
        }
        if (effectiveness >= 0.58) {
            return "보조 도구";
        }
        if (effectiveness >= 0.45) {
            return "관찰";
        }
        return "주의";
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int parsed = Integer.parseInt(systemSettings.value(key, String.valueOf(fallback)).trim());
            return Math.max(min, Math.min(max, parsed));
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private double doubleSetting(String key, double fallback, double min, double max) {
        try {
            return clamp(Double.parseDouble(systemSettings.value(key, String.valueOf(fallback)).trim()), min, max);
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private double nullToZero(Double value) {
        return value == null || value.isNaN() || value.isInfinite() ? 0 : value;
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private record Evaluation(Double accuracy, int signals, Double averageScore) {
    }

    private record StrategyResult(
            double startingCapital,
            double finalCapital,
            double returnPercent,
            Double maxDrawdownPercent,
            Double sharpeRatio,
            double tradeCostAmount,
            double winRate,
            int trades,
            List<EquityPoint> equityCurve
    ) {
    }

    private record FeeModel(double feeRate, double slippageRate) {
    }

    private record EquityPoint(LocalDate date, double equity) {
    }

    private record WalkForwardResult(Double score, List<BacktestWalkForwardWindowDto> windows) {
    }
}
