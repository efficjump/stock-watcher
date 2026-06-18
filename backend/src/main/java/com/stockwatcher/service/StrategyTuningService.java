package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.BacktestRun;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.StrategyTuningRun;
import com.stockwatcher.dto.IndicatorMetricDto;
import com.stockwatcher.dto.StrategyTuningItemDto;
import com.stockwatcher.dto.StrategyTuningRunResponse;
import com.stockwatcher.repository.BacktestRunRepository;
import com.stockwatcher.repository.StockIndicatorSettingRepository;
import com.stockwatcher.repository.StrategyTuningRunRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class StrategyTuningService {
    private static final TypeReference<List<IndicatorMetricDto>> METRIC_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<StrategyTuningItemDto>> TUNING_ITEM_LIST_TYPE = new TypeReference<>() {
    };

    private final StockTargetService stockTargetService;
    private final StockIndicatorSettingRepository settingRepository;
    private final BacktestRunRepository backtestRunRepository;
    private final StrategyTuningRunRepository tuningRunRepository;
    private final SystemSettingService settings;
    private final AiClientService aiClientService;
    private final ObjectMapper objectMapper;

    public StrategyTuningService(
            StockTargetService stockTargetService,
            StockIndicatorSettingRepository settingRepository,
            BacktestRunRepository backtestRunRepository,
            StrategyTuningRunRepository tuningRunRepository,
            SystemSettingService settings,
            AiClientService aiClientService,
            ObjectMapper objectMapper
    ) {
        this.stockTargetService = stockTargetService;
        this.settingRepository = settingRepository;
        this.backtestRunRepository = backtestRunRepository;
        this.tuningRunRepository = tuningRunRepository;
        this.settings = settings;
        this.aiClientService = aiClientService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public StrategyTuningRunResponse suggest(Long targetId, boolean includeAi) {
        StockTarget target = stockTargetService.getEntity(targetId);
        stockTargetService.createMissingIndicatorSettings(target);
        BacktestRun latest = backtestRunRepository.findTop20ByStockTargetOrderByCreatedAtDesc(target).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("전략 튜닝 전에 백테스트를 먼저 실행하세요."));
        List<IndicatorMetricDto> metrics = readMetrics(latest.getIndicatorMetricsJson());
        Map<String, IndicatorMetricDto> metricsByCode = new LinkedHashMap<>();
        metrics.forEach(metric -> metricsByCode.put(codeKey(metric.code()), metric));
        List<StockIndicatorSetting> currentSettings = settingRepository.findByStockTargetOrderByIndicatorDefinition_NameAsc(target);
        List<StrategyTuningItemDto> recommendations = currentSettings.stream()
                .map(setting -> recommendation(setting, metricsByCode.get(codeKey(setting.getIndicatorDefinition().getCode()))))
                .sorted(Comparator
                        .comparing((StrategyTuningItemDto item) -> actionRank(item.action()))
                        .thenComparing(item -> nullToZero(item.effectivenessScore()), Comparator.reverseOrder()))
                .toList();
        String summary = summary(recommendations);
        String aiInsight = includeAi ? aiClientService.recommendStrategyTuning(target, metrics, recommendations) : null;

        StrategyTuningRun run = new StrategyTuningRun();
        run.setStockTarget(target);
        run.setSummary(summary);
        run.setRecommendationsJson(writeJson(recommendations));
        run.setAiInsight(aiInsight);
        return response(tuningRunRepository.save(run));
    }

    public List<StrategyTuningRunResponse> history(Long targetId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        return tuningRunRepository.findTop10ByStockTargetOrderByCreatedAtDesc(target).stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public StrategyTuningRunResponse apply(Long targetId, Long runId) {
        StockTarget target = stockTargetService.getEntity(targetId);
        StrategyTuningRun run = tuningRunRepository.findByIdAndStockTarget(runId, target)
                .orElseThrow(() -> new IllegalArgumentException("전략 튜닝 기록을 찾을 수 없습니다."));
        Map<String, StrategyTuningItemDto> recommendations = new LinkedHashMap<>();
        readRecommendations(run.getRecommendationsJson()).forEach(item -> recommendations.put(codeKey(item.indicatorCode()), item));
        for (StockIndicatorSetting setting : settingRepository.findByStockTargetOrderByIndicatorDefinition_NameAsc(target)) {
            StrategyTuningItemDto recommendation = recommendations.get(codeKey(setting.getIndicatorDefinition().getCode()));
            if (recommendation == null) {
                continue;
            }
            setting.setEnabled(recommendation.suggestedEnabled());
            setting.setWeight(clamp(recommendation.suggestedWeight(), 0, 5));
            settingRepository.save(setting);
        }
        run.setApplied(true);
        run.setAppliedAt(Instant.now());
        return response(tuningRunRepository.save(run));
    }

    private StrategyTuningItemDto recommendation(StockIndicatorSetting setting, IndicatorMetricDto metric) {
        double maxWeight = doubleSetting("strategy.maxIndicatorWeight", 3.0, 0.2, 5.0);
        double minWeight = doubleSetting("strategy.minIndicatorWeight", 0.25, 0.0, 2.0);
        double core = doubleSetting("strategy.coreEffectivenessThreshold", 0.70, 0.1, 1.0);
        double helper = doubleSetting("strategy.helperEffectivenessThreshold", 0.58, 0.1, 1.0);
        double disable = doubleSetting("strategy.disableEffectivenessThreshold", 0.42, 0.0, 1.0);
        int minSignals = intSetting("strategy.minBacktestSignals", 4, 0, 100);

        double currentWeight = setting.getWeight();
        boolean currentEnabled = setting.isEnabled();
        String code = setting.getIndicatorDefinition().getCode();
        String name = setting.getIndicatorDefinition().getName();
        if (metric == null || metric.testSignals() < minSignals || metric.effectivenessScore() == null) {
            return new StrategyTuningItemDto(
                    code,
                    name,
                    "WATCH",
                    currentEnabled,
                    currentEnabled,
                    round(currentWeight),
                    round(currentWeight),
                    metric == null ? null : metric.effectivenessScore(),
                    "검증 신호 수가 부족해 설정을 유지하고 다음 백테스트를 기다립니다."
            );
        }

        double effectiveness = metric.effectivenessScore();
        if (effectiveness >= core) {
            double nextWeight = Math.min(maxWeight, Math.max(currentWeight + 0.35, 1.35));
            return new StrategyTuningItemDto(code, name, currentEnabled ? "INCREASE_WEIGHT" : "ENABLE", currentEnabled, true, round(currentWeight), round(nextWeight), effectiveness, "테스트 효과성과 안정성이 높아 핵심 지표 후보입니다.");
        }
        if (effectiveness >= helper) {
            double nextWeight = Math.min(maxWeight, Math.max(currentWeight, 1.0));
            return new StrategyTuningItemDto(code, name, currentEnabled ? "KEEP" : "ENABLE", currentEnabled, true, round(currentWeight), round(nextWeight), effectiveness, "보조 지표로 유지할 만한 성능입니다.");
        }
        if (effectiveness <= disable) {
            double nextWeight = Math.max(minWeight, currentWeight * 0.5);
            return new StrategyTuningItemDto(code, name, currentEnabled ? "DISABLE" : "WATCH", currentEnabled, false, round(currentWeight), round(nextWeight), effectiveness, "최근 테스트 성능이 낮아 신호 반영을 줄입니다.");
        }
        double nextWeight = Math.max(minWeight, Math.min(currentWeight, 0.75));
        return new StrategyTuningItemDto(code, name, "DECREASE_WEIGHT", currentEnabled, currentEnabled, round(currentWeight), round(nextWeight), effectiveness, "명확한 우위가 없어 가중치를 낮춰 과신을 줄입니다.");
    }

    private StrategyTuningRunResponse response(StrategyTuningRun run) {
        return new StrategyTuningRunResponse(
                run.getId(),
                run.getStockTarget().getId(),
                run.getStockTarget().getSymbol(),
                run.getSummary(),
                run.isApplied(),
                run.getAppliedAt(),
                run.getCreatedAt(),
                run.getAiInsight(),
                readRecommendations(run.getRecommendationsJson())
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

    private List<StrategyTuningItemDto> readRecommendations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, TUNING_ITEM_LIST_TYPE);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ignored) {
            return "[]";
        }
    }

    private String summary(List<StrategyTuningItemDto> recommendations) {
        long enable = recommendations.stream().filter(item -> List.of("ENABLE", "INCREASE_WEIGHT").contains(item.action())).count();
        long reduce = recommendations.stream().filter(item -> List.of("DISABLE", "DECREASE_WEIGHT").contains(item.action())).count();
        return "강화 후보 %d개, 축소 후보 %d개, 유지/관찰 %d개입니다. 적용 전 다른 기간 백테스트로 한 번 더 검증하세요."
                .formatted(enable, reduce, recommendations.size() - enable - reduce);
    }

    private int actionRank(String action) {
        return switch (action) {
            case "ENABLE", "INCREASE_WEIGHT" -> 0;
            case "DISABLE", "DECREASE_WEIGHT" -> 1;
            default -> 2;
        };
    }

    private double doubleSetting(String key, double fallback, double min, double max) {
        try {
            double parsed = Double.parseDouble(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, parsed));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int parsed = Integer.parseInt(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, parsed));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private double nullToZero(Double value) {
        return value == null || value.isNaN() || value.isInfinite() ? 0 : value;
    }

    private String codeKey(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
