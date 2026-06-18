package com.stockwatcher.web;

import com.stockwatcher.dto.AnalysisResponse;
import com.stockwatcher.dto.AssetPositionRequest;
import com.stockwatcher.dto.AssetPositionResponse;
import com.stockwatcher.dto.BacktestRequest;
import com.stockwatcher.dto.BacktestResponse;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.IndicatorSettingRequest;
import com.stockwatcher.dto.IndicatorSettingResponse;
import com.stockwatcher.dto.InvestmentMemoRequest;
import com.stockwatcher.dto.InvestmentMemoResponse;
import com.stockwatcher.dto.StockTargetRequest;
import com.stockwatcher.dto.StockTargetResponse;
import com.stockwatcher.dto.StrategyTuningRunResponse;
import com.stockwatcher.dto.ThemeNewsItemDto;
import com.stockwatcher.dto.TradeExecutionRequest;
import com.stockwatcher.dto.TradeExecutionResponse;
import com.stockwatcher.service.AnalysisService;
import com.stockwatcher.service.AssetPositionService;
import com.stockwatcher.service.BacktestService;
import com.stockwatcher.service.InvestmentMemoService;
import com.stockwatcher.service.StockTargetService;
import com.stockwatcher.service.StrategyTuningService;
import com.stockwatcher.service.ThemeResearchService;
import com.stockwatcher.service.TradeExecutionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stocks")
public class StockTargetController {
    private final StockTargetService stockTargetService;
    private final AnalysisService analysisService;
    private final BacktestService backtestService;
    private final AssetPositionService assetPositionService;
    private final ThemeResearchService themeResearchService;
    private final InvestmentMemoService investmentMemoService;
    private final StrategyTuningService strategyTuningService;
    private final TradeExecutionService tradeExecutionService;

    public StockTargetController(
            StockTargetService stockTargetService,
            AnalysisService analysisService,
            BacktestService backtestService,
            AssetPositionService assetPositionService,
            ThemeResearchService themeResearchService,
            InvestmentMemoService investmentMemoService,
            StrategyTuningService strategyTuningService,
            TradeExecutionService tradeExecutionService
    ) {
        this.stockTargetService = stockTargetService;
        this.analysisService = analysisService;
        this.backtestService = backtestService;
        this.assetPositionService = assetPositionService;
        this.themeResearchService = themeResearchService;
        this.investmentMemoService = investmentMemoService;
        this.strategyTuningService = strategyTuningService;
        this.tradeExecutionService = tradeExecutionService;
    }

    @GetMapping
    public List<StockTargetResponse> list() {
        return stockTargetService.list();
    }

    @GetMapping("/{id}")
    public StockTargetResponse get(@PathVariable Long id) {
        return stockTargetService.get(id);
    }

    @PostMapping
    public StockTargetResponse create(@Valid @RequestBody StockTargetRequest request) {
        return stockTargetService.create(request);
    }

    @PutMapping("/{id}")
    public StockTargetResponse update(@PathVariable Long id, @Valid @RequestBody StockTargetRequest request) {
        return stockTargetService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        stockTargetService.delete(id);
    }

    @GetMapping("/positions")
    public List<AssetPositionResponse> positions() {
        return assetPositionService.list();
    }

    @GetMapping("/{id}/position")
    public AssetPositionResponse position(@PathVariable Long id) {
        return assetPositionService.get(id);
    }

    @PutMapping("/{id}/position")
    public AssetPositionResponse savePosition(
            @PathVariable Long id,
            @Valid @RequestBody AssetPositionRequest request
    ) {
        return assetPositionService.upsert(id, request);
    }

    @DeleteMapping("/{id}/position")
    public void deletePosition(@PathVariable Long id) {
        assetPositionService.delete(id);
    }

    @GetMapping("/{id}/trades")
    public List<TradeExecutionResponse> trades(@PathVariable Long id) {
        return tradeExecutionService.list(id);
    }

    @PostMapping("/{id}/trades")
    public TradeExecutionResponse createTrade(
            @PathVariable Long id,
            @Valid @RequestBody TradeExecutionRequest request
    ) {
        return tradeExecutionService.create(id, request);
    }

    @PutMapping("/{id}/trades/{tradeId}")
    public TradeExecutionResponse updateTrade(
            @PathVariable Long id,
            @PathVariable Long tradeId,
            @Valid @RequestBody TradeExecutionRequest request
    ) {
        return tradeExecutionService.update(id, tradeId, request);
    }

    @DeleteMapping("/{id}/trades/{tradeId}")
    public void deleteTrade(@PathVariable Long id, @PathVariable Long tradeId) {
        tradeExecutionService.delete(id, tradeId);
    }

    @GetMapping("/{id}/settings")
    public List<IndicatorSettingResponse> settings(@PathVariable Long id) {
        return stockTargetService.settings(id);
    }

    @PostMapping("/{id}/settings")
    public IndicatorSettingResponse upsertSetting(
            @PathVariable Long id,
            @Valid @RequestBody IndicatorSettingRequest request
    ) {
        return stockTargetService.upsertSetting(id, request);
    }

    @GetMapping("/{id}/candles")
    public List<CandleDto> candles(
            @PathVariable Long id,
            @RequestParam(required = false) String range,
            @RequestParam(required = false) String interval
    ) {
        return analysisService.candles(id, range, interval);
    }

    @GetMapping("/{id}/analysis")
    public AnalysisResponse analyze(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean includeAi,
            @RequestParam(required = false) String range,
            @RequestParam(required = false) String interval
    ) {
        return analysisService.analyze(id, includeAi, range, interval);
    }

    @GetMapping("/{id}/analysis/history")
    public List<AnalysisResponse> analysisHistory(@PathVariable Long id) {
        return analysisService.history(id);
    }

    @GetMapping("/{id}/theme-news")
    public List<ThemeNewsItemDto> themeNews(@PathVariable Long id) {
        return themeResearchService.stockArticles(id);
    }

    @GetMapping("/{id}/memos")
    public List<InvestmentMemoResponse> memos(@PathVariable Long id) {
        return investmentMemoService.list(id);
    }

    @PostMapping("/{id}/memos")
    public InvestmentMemoResponse createMemo(
            @PathVariable Long id,
            @Valid @RequestBody InvestmentMemoRequest request
    ) {
        return investmentMemoService.create(id, request);
    }

    @PutMapping("/{id}/memos/{memoId}")
    public InvestmentMemoResponse updateMemo(
            @PathVariable Long id,
            @PathVariable Long memoId,
            @Valid @RequestBody InvestmentMemoRequest request
    ) {
        return investmentMemoService.update(id, memoId, request);
    }

    @DeleteMapping("/{id}/memos/{memoId}")
    public void deleteMemo(@PathVariable Long id, @PathVariable Long memoId) {
        investmentMemoService.delete(id, memoId);
    }

    @PostMapping("/{id}/memos/{memoId}/review")
    public InvestmentMemoResponse reviewMemo(
            @PathVariable Long id,
            @PathVariable Long memoId,
            @RequestParam(defaultValue = "true") boolean includeAi
    ) {
        return investmentMemoService.review(id, memoId, includeAi);
    }

    @PostMapping("/{id}/backtests")
    public BacktestResponse runBacktest(
            @PathVariable Long id,
            @Valid @RequestBody BacktestRequest request
    ) {
        return backtestService.run(id, request);
    }

    @GetMapping("/{id}/backtests")
    public List<BacktestResponse> backtestHistory(@PathVariable Long id) {
        return backtestService.history(id);
    }

    @PostMapping("/{id}/strategy-tuning")
    public StrategyTuningRunResponse suggestStrategyTuning(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean includeAi
    ) {
        return strategyTuningService.suggest(id, includeAi);
    }

    @GetMapping("/{id}/strategy-tuning")
    public List<StrategyTuningRunResponse> strategyTuningHistory(@PathVariable Long id) {
        return strategyTuningService.history(id);
    }

    @PostMapping("/{id}/strategy-tuning/{runId}/apply")
    public StrategyTuningRunResponse applyStrategyTuning(@PathVariable Long id, @PathVariable Long runId) {
        return strategyTuningService.apply(id, runId);
    }
}
