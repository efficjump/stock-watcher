package com.stockwatcher.service;

import com.stockwatcher.domain.AppUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.IndicatorSettingRequest;
import com.stockwatcher.dto.IndicatorSettingResponse;
import com.stockwatcher.dto.StockTargetRequest;
import com.stockwatcher.dto.StockTargetResponse;
import com.stockwatcher.repository.AnalysisRunRepository;
import com.stockwatcher.repository.AssetPositionRepository;
import com.stockwatcher.repository.BacktestRunRepository;
import com.stockwatcher.repository.IndicatorDefinitionRepository;
import com.stockwatcher.repository.InvestmentMemoRepository;
import com.stockwatcher.repository.MarketEventRepository;
import com.stockwatcher.repository.StockIndicatorSettingRepository;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.repository.StrategyTuningRunRepository;
import com.stockwatcher.repository.TradeExecutionLogRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
public class StockTargetService {
    private final StockTargetRepository stockTargetRepository;
    private final IndicatorDefinitionRepository indicatorDefinitionRepository;
    private final StockIndicatorSettingRepository settingRepository;
    private final AnalysisRunRepository analysisRunRepository;
    private final BacktestRunRepository backtestRunRepository;
    private final AssetPositionRepository assetPositionRepository;
    private final InvestmentMemoRepository investmentMemoRepository;
    private final MarketEventRepository marketEventRepository;
    private final StrategyTuningRunRepository strategyTuningRunRepository;
    private final TradeExecutionLogRepository tradeExecutionLogRepository;
    private final MarketDataService marketDataService;
    private final CurrentUserService currentUserService;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;

    public StockTargetService(
            StockTargetRepository stockTargetRepository,
            IndicatorDefinitionRepository indicatorDefinitionRepository,
            StockIndicatorSettingRepository settingRepository,
            AnalysisRunRepository analysisRunRepository,
            BacktestRunRepository backtestRunRepository,
            AssetPositionRepository assetPositionRepository,
            InvestmentMemoRepository investmentMemoRepository,
            MarketEventRepository marketEventRepository,
            StrategyTuningRunRepository strategyTuningRunRepository,
            TradeExecutionLogRepository tradeExecutionLogRepository,
            MarketDataService marketDataService,
            CurrentUserService currentUserService,
            DtoMapper mapper,
            ObjectMapper objectMapper
    ) {
        this.stockTargetRepository = stockTargetRepository;
        this.indicatorDefinitionRepository = indicatorDefinitionRepository;
        this.settingRepository = settingRepository;
        this.analysisRunRepository = analysisRunRepository;
        this.backtestRunRepository = backtestRunRepository;
        this.assetPositionRepository = assetPositionRepository;
        this.investmentMemoRepository = investmentMemoRepository;
        this.marketEventRepository = marketEventRepository;
        this.strategyTuningRunRepository = strategyTuningRunRepository;
        this.tradeExecutionLogRepository = tradeExecutionLogRepository;
        this.marketDataService = marketDataService;
        this.currentUserService = currentUserService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    public List<StockTargetResponse> list() {
        return stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser()).stream()
                .map(mapper::stockTarget)
                .toList();
    }

    public StockTarget getEntity(Long id) {
        return stockTargetRepository.findByIdAndOwner(id, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("종목을 찾을 수 없습니다."));
    }

    public StockTargetResponse get(Long id) {
        return mapper.stockTarget(getEntity(id));
    }

    @Transactional
    public StockTargetResponse create(StockTargetRequest request) {
        AppUser owner = currentUserService.requireUser();
        String symbol = resolveSymbol(request.symbol());
        stockTargetRepository.findByOwnerAndSymbol(owner, symbol).ifPresent(existing -> {
            throw new IllegalArgumentException("이미 등록된 종목입니다: " + symbol);
        });

        StockTarget target = new StockTarget();
        target.setOwner(owner);
        apply(target, request, symbol);
        refreshMetadataBestEffort(target);
        StockTarget saved = stockTargetRepository.save(target);
        createMissingIndicatorSettings(saved);
        return mapper.stockTarget(saved);
    }

    @Transactional
    public StockTargetResponse update(Long id, StockTargetRequest request) {
        AppUser owner = currentUserService.requireUser();
        StockTarget target = getEntity(id);
        String nextSymbol = resolveSymbol(request.symbol());
        stockTargetRepository.findByOwnerAndSymbol(owner, nextSymbol).ifPresent(existing -> {
            if (!existing.getId().equals(target.getId())) {
                throw new IllegalArgumentException("이미 등록된 종목입니다: " + nextSymbol);
            }
        });
        apply(target, request, nextSymbol);
        refreshMetadataBestEffort(target);
        return mapper.stockTarget(stockTargetRepository.save(target));
    }

    @Transactional
    public void delete(Long id) {
        StockTarget target = getEntity(id);
        settingRepository.deleteByStockTarget(target);
        analysisRunRepository.deleteByStockTarget(target);
        backtestRunRepository.deleteByStockTarget(target);
        assetPositionRepository.deleteByStockTarget(target);
        investmentMemoRepository.deleteByStockTarget(target);
        marketEventRepository.deleteByStockTarget(target);
        strategyTuningRunRepository.deleteByStockTarget(target);
        tradeExecutionLogRepository.deleteByStockTarget(target);
        stockTargetRepository.delete(target);
    }

    @Transactional
    public List<IndicatorSettingResponse> settings(Long targetId) {
        StockTarget target = getEntity(targetId);
        createMissingIndicatorSettings(target);
        return settingRepository.findByStockTargetOrderByIndicatorDefinition_NameAsc(target)
                .stream()
                .map(mapper::indicatorSetting)
                .toList();
    }

    @Transactional
    public IndicatorSettingResponse upsertSetting(Long targetId, IndicatorSettingRequest request) {
        StockTarget target = getEntity(targetId);
        IndicatorDefinition definition = indicatorDefinitionRepository.findById(request.indicatorDefinitionId())
                .orElseThrow(() -> new IllegalArgumentException("지표 정의를 찾을 수 없습니다."));
        StockIndicatorSetting setting = settingRepository.findByStockTargetAndIndicatorDefinition(target, definition)
                .orElseGet(() -> {
                    StockIndicatorSetting created = new StockIndicatorSetting();
                    created.setStockTarget(target);
                    created.setIndicatorDefinition(definition);
                    return created;
                });
        if (request.enabled() != null) {
            setting.setEnabled(request.enabled());
        }
        if (request.weight() != null) {
            setting.setWeight(request.weight());
        }
        if (request.paramsJson() != null) {
            setting.setParamsJson(validateJson(request.paramsJson()));
        }
        return mapper.indicatorSetting(settingRepository.save(setting));
    }

    @Transactional
    public void createMissingIndicatorSettings(StockTarget target) {
        List<IndicatorDefinition> definitions = indicatorDefinitionRepository.findByEnabledTrueOrderByCategoryAscNameAsc();
        for (IndicatorDefinition definition : definitions) {
            if (settingRepository.findByStockTargetAndIndicatorDefinition(target, definition).isPresent()) {
                continue;
            }
            StockIndicatorSetting setting = new StockIndicatorSetting();
            setting.setStockTarget(target);
            setting.setIndicatorDefinition(definition);
            setting.setEnabled(true);
            setting.setWeight(defaultWeight(definition));
            setting.setParamsJson("{}");
            settingRepository.save(setting);
        }
    }

    private double defaultWeight(IndicatorDefinition definition) {
        try {
            JsonNode root = objectMapper.readTree(definition.getDefaultParamsJson());
            JsonNode weight = root.path("defaultWeight");
            if (weight.isNumber()) {
                return Math.max(0, Math.min(5, weight.asDouble()));
            }
        } catch (Exception ignored) {
            // Invalid defaults are rejected when definitions are saved; fallback keeps legacy data usable.
        }
        return 1.0;
    }

    private void apply(StockTarget target, StockTargetRequest request, String resolvedSymbol) {
        target.setSymbol(resolvedSymbol);
        target.setName(blankToNull(request.name()));
        target.setExchangeName(blankToNull(request.exchangeName()));
        target.setCurrency(blankToNull(request.currency()));
        target.setActive(request.active() == null || request.active());
        if (request.refreshIntervalSeconds() != null) {
            target.setRefreshIntervalSeconds(request.refreshIntervalSeconds());
        }
        target.setChartRange(blankToDefault(request.chartRange(), "5d"));
        target.setChartInterval(blankToDefault(request.chartInterval(), "1m"));
        target.setNote(blankToNull(request.note()));
    }

    private void refreshMetadataBestEffort(StockTarget target) {
        try {
            MarketSeries series = marketDataService.fetchSeries(target.getSymbol(), "5d", "1d");
            if (target.getExchangeName() == null) {
                target.setExchangeName(series.exchangeName());
            }
            if (target.getCurrency() == null) {
                target.setCurrency(series.currency());
            }
            BigDecimal price = series.regularMarketPrice();
            if (price == null) {
                price = BigDecimal.valueOf(series.candles().get(series.candles().size() - 1).close());
            }
            target.setLastPrice(price);
        } catch (Exception ignored) {
            // A target can still be managed when the market data provider is temporarily unavailable.
        }
    }

    private String validateJson(String value) {
        try {
            objectMapper.readTree(value);
            return value;
        } catch (Exception exception) {
            throw new IllegalArgumentException("파라미터는 올바른 JSON이어야 합니다.");
        }
    }

    private String normalizeSymbol(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("종목 심볼은 필수입니다.");
        }
        return symbol.trim().toUpperCase(Locale.ROOT);
    }

    private String resolveSymbol(String symbol) {
        String normalized = normalizeSymbol(symbol);
        if (normalized.matches("\\d{6}")) {
            return marketDataService.resolveTradableSymbol(normalized);
        }
        return normalized;
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
