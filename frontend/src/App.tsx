import {
  AlertCircle,
  Bot,
  BrainCircuit,
  Crosshair,
  Gauge,
  LogOut,
  Newspaper,
  RadioTower,
  RefreshCw,
  Shield,
  SlidersHorizontal,
  Target,
  UserCog,
  UserRound,
  Wifi,
} from 'lucide-react';
import { type FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AnalysisPanel } from './components/AnalysisPanel';
import { AportalWidget } from './components/AportalWidget';
import { AssetPositionPanel } from './components/AssetPositionPanel';
import { BacktestPanel } from './components/BacktestPanel';
import { ChartPanel } from './components/ChartPanel';
import { ConfirmDialog, type ConfirmRequest } from './components/ConfirmDialog';
import { IndicatorSettings } from './components/IndicatorSettings';
import { InvestmentMemoPanel } from './components/InvestmentMemoPanel';
import { MarkdownText } from './components/MarkdownText';
import { NotificationCenter } from './components/NotificationCenter';
import { OperationsPanel } from './components/OperationsPanel';
import { OrderSimulatorPanel } from './components/OrderSimulatorPanel';
import { PortfolioDashboardPanel } from './components/PortfolioDashboardPanel';
import { ReasonComparisonPanel } from './components/ReasonComparisonPanel';
import { SettingsPanel } from './components/SettingsPanel';
import { SignalConflictPanel } from './components/SignalConflictPanel';
import { SignalTimelinePanel } from './components/SignalTimelinePanel';
import { StockForm } from './components/StockForm';
import { StockNewsPanel } from './components/StockNewsPanel';
import { StrategyTuningPanel } from './components/StrategyTuningPanel';
import { TargetList } from './components/TargetList';
import { ThemeResearchPanel } from './components/ThemeResearchPanel';
import { TradeExecutionPanel } from './components/TradeExecutionPanel';
import { Button } from './components/ui/button';
import { Tabs, TabsList, TabsTrigger } from './components/ui/tabs';
import { api, ApiError } from './lib/api';
import {
  DEFAULT_CHART_INTERVAL,
  DEFAULT_CHART_RANGE,
  isChartInterval,
  isChartRange,
} from './lib/chartOptions';
import {
  buildSymbolDisplayLookup,
  normalizeSymbol,
  stockDisplayName,
  stockSecondaryLabel,
} from './lib/display';
import { connectRealtime, type RealtimeStatus } from './lib/realtime';
import type {
  AnalysisResponse,
  AlertActionItemRequest,
  AuthRequest,
  AuthUser,
  AssetPosition,
  AssetPositionRequest,
  BacktestResponse,
  Candle,
  CandidateInsight,
  ChartEvent,
  IndicatorSetting,
  InvestmentMemo,
  InvestmentMemoRequest,
  MarketDataProviderStatus,
  MarketEvent,
  NotificationDelivery,
  NotificationDispatchResponse,
  PortfolioDashboard,
  RebalanceProposal,
  SignalTimelineItem,
  StockTarget,
  StockTargetRequest,
  StrategyTuningRun,
  SystemSetting,
  ThemeNewsItem,
  ThemeResearchRun,
  ThemeStockRecommendation,
  ThemeWatch,
  ThemeWatchRequest,
  TradeExecution,
  TradeExecutionRequest,
} from './types/api';

type ConfigTab = 'target' | 'assets' | 'tools' | 'system';
type ViewMode = 'dashboard' | 'overview' | 'analysis' | 'themes' | 'backtest' | 'settings';
type AnalysisRunMode = 'basic' | 'ai';
type ThemeRunMode = 'collect' | 'ai';
type NoticeTone = 'success' | 'info';
type NoticeState = { id: number; tone: NoticeTone; message: string; closing: boolean };
const HOME_VIEW_MODE: ViewMode = 'dashboard';
const CHART_PREFERENCE_STORAGE_PREFIX = 'stock-watcher.chartPreference';
const NOTICE_VISIBLE_MS = 5000;
const NOTICE_DISMISS_ANIMATION_MS = 220;

export default function App() {
  const [stocks, setStocks] = useState<StockTarget[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [candles, setCandles] = useState<Candle[]>([]);
  const [analysis, setAnalysis] = useState<AnalysisResponse | null>(null);
  const [signalTimeline, setSignalTimeline] = useState<SignalTimelineItem[]>([]);
  const [assetPosition, setAssetPosition] = useState<AssetPosition | null>(null);
  const [tradeExecutions, setTradeExecutions] = useState<TradeExecution[]>([]);
  const [indicatorSettings, setIndicatorSettings] = useState<IndicatorSetting[]>([]);
  const [backtests, setBacktests] = useState<BacktestResponse[]>([]);
  const [systemSettings, setSystemSettings] = useState<SystemSetting[]>([]);
  const [stockThemeNews, setStockThemeNews] = useState<ThemeNewsItem[]>([]);
  const [stockEvents, setStockEvents] = useState<ChartEvent[]>([]);
  const [investmentMemos, setInvestmentMemos] = useState<InvestmentMemo[]>([]);
  const [portfolioDashboard, setPortfolioDashboard] = useState<PortfolioDashboard | null>(null);
  const [marketProviders, setMarketProviders] = useState<MarketDataProviderStatus[]>([]);
  const [marketEvents, setMarketEvents] = useState<MarketEvent[]>([]);
  const [notificationDeliveries, setNotificationDeliveries] = useState<NotificationDelivery[]>([]);
  const [notificationResult, setNotificationResult] = useState<NotificationDispatchResponse | null>(null);
  const [rebalanceProposal, setRebalanceProposal] = useState<RebalanceProposal | null>(null);
  const [strategyTunings, setStrategyTunings] = useState<StrategyTuningRun[]>([]);
  const [themes, setThemes] = useState<ThemeWatch[]>([]);
  const [selectedThemeId, setSelectedThemeId] = useState<number | null>(null);
  const [themeRuns, setThemeRuns] = useState<ThemeResearchRun[]>([]);
  const [authUser, setAuthUser] = useState<AuthUser | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [authBusy, setAuthBusy] = useState(false);
  const [authMode, setAuthMode] = useState<'login' | 'register'>('login');
  const [authError, setAuthError] = useState<string | null>(null);
  const [configTab, setConfigTab] = useState<ConfigTab>('target');
  const [viewMode, setViewMode] = useState<ViewMode>(HOME_VIEW_MODE);
  const [chartRange, setChartRange] = useState(() => loadChartPreference().range);
  const [chartInterval, setChartInterval] = useState(() => loadChartPreference().interval);
  const [loading, setLoading] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const [analysisRunMode, setAnalysisRunMode] = useState<AnalysisRunMode | null>(null);
  const [backtestRunning, setBacktestRunning] = useState(false);
  const [themeRunning, setThemeRunning] = useState(false);
  const [themeRunMode, setThemeRunMode] = useState<ThemeRunMode | null>(null);
  const [themeSaving, setThemeSaving] = useState(false);
  const [addingThemeCandidateSymbol, setAddingThemeCandidateSymbol] = useState<string | null>(null);
  const [notificationBusy, setNotificationBusy] = useState(false);
  const [calendarRefreshing, setCalendarRefreshing] = useState(false);
  const [strategyTuningRunning, setStrategyTuningRunning] = useState(false);
  const [applyingStrategyTuningId, setApplyingStrategyTuningId] = useState<number | null>(null);
  const [memoSaving, setMemoSaving] = useState(false);
  const [tradeSaving, setTradeSaving] = useState(false);
  const [positionSaving, setPositionSaving] = useState(false);
  const [savingIndicatorId, setSavingIndicatorId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<NoticeState | null>(null);
  const [confirmRequest, setConfirmRequest] = useState<ConfirmRequest | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [realtimeStatus, setRealtimeStatus] = useState<RealtimeStatus>('connecting');
  const selectedIdRef = useRef<number | null>(null);
  const selectedThemeIdRef = useRef<number | null>(null);
  const chartRangeRef = useRef(chartRange);
  const chartIntervalRef = useRef(chartInterval);
  const chartPreferenceOwnerRef = useRef<number | null>(null);
  const noticeSequenceRef = useRef(0);
  const noticeTimersRef = useRef<number[]>([]);

  const resetPersonalState = useCallback(() => {
    selectedIdRef.current = null;
    selectedThemeIdRef.current = null;
    setStocks([]);
    setSelectedId(null);
    setCandles([]);
    setAnalysis(null);
    setSignalTimeline([]);
    setAssetPosition(null);
    setTradeExecutions([]);
    setIndicatorSettings([]);
    setBacktests([]);
    setSystemSettings([]);
    setStockThemeNews([]);
    setStockEvents([]);
    setInvestmentMemos([]);
    setPortfolioDashboard(null);
    setMarketProviders([]);
    setMarketEvents([]);
    setNotificationDeliveries([]);
    setNotificationResult(null);
    setRebalanceProposal(null);
    setStrategyTunings([]);
    setThemes([]);
    setSelectedThemeId(null);
    setThemeRuns([]);
    setError(null);
    setNotice(null);
    setConfirmRequest(null);
    setRealtimeStatus('disconnected');
  }, []);

  const selectedStock = useMemo(
    () => stocks.find((stock) => stock.id === selectedId) ?? null,
    [stocks, selectedId],
  );
  const selectedTheme = useMemo(
    () => themes.find((theme) => theme.id === selectedThemeId) ?? null,
    [themes, selectedThemeId],
  );
  const symbolDisplayLookup = useMemo(() => buildSymbolDisplayLookup(stocks), [stocks]);
  const activeIndicatorCount = useMemo(
    () => indicatorSettings.filter((setting) => setting.enabled).length,
    [indicatorSettings],
  );
  const systemErrorMessage = useMemo(
    () => (error ? humanizeErrorMessage(error) : null),
    [error],
  );

  const clearNoticeTimers = useCallback(() => {
    noticeTimersRef.current.forEach((timer) => window.clearTimeout(timer));
    noticeTimersRef.current = [];
  }, []);

  const dismissNotice = useCallback(() => {
    clearNoticeTimers();
    setNotice((current) => (current ? { ...current, closing: true } : current));
    const timer = window.setTimeout(() => {
      setNotice(null);
    }, NOTICE_DISMISS_ANIMATION_MS);
    noticeTimersRef.current.push(timer);
  }, [clearNoticeTimers]);

  const showNotice = useCallback((message: string, tone: NoticeTone = 'success') => {
    clearNoticeTimers();
    const id = noticeSequenceRef.current + 1;
    noticeSequenceRef.current = id;
    setNotice({ id, tone, message, closing: false });
    const timer = window.setTimeout(() => {
      setNotice((current) => (current?.id === id ? { ...current, closing: true } : current));
      const removeTimer = window.setTimeout(() => {
        setNotice((current) => (current?.id === id ? null : current));
      }, NOTICE_DISMISS_ANIMATION_MS);
      noticeTimersRef.current.push(removeTimer);
    }, NOTICE_VISIBLE_MS);
    noticeTimersRef.current.push(timer);
  }, [clearNoticeTimers]);

  useEffect(() => () => clearNoticeTimers(), [clearNoticeTimers]);

  const handleError = useCallback((cause: unknown) => {
    if (cause instanceof ApiError && cause.status === 401) {
      setAuthUser(null);
      resetPersonalState();
      setAuthError('세션이 만료되었습니다. 다시 로그인해주세요.');
      return;
    }
    setError(cause instanceof Error ? cause.message : '요청 처리 중 오류가 발생했습니다.');
  }, [resetPersonalState]);

  const runConfirm = async () => {
    if (!confirmRequest) return;
    setConfirmBusy(true);
    try {
      await confirmRequest.onConfirm();
      setConfirmRequest(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setConfirmBusy(false);
    }
  };

  const loadStocks = useCallback(async () => {
    const next = await api.stocks();
    setStocks(sortStocks(next));
    if (next.length === 0) {
      setSelectedId(null);
    } else if (!selectedIdRef.current || !next.some((stock) => stock.id === selectedIdRef.current)) {
      setSelectedId(next[0].id);
    }
  }, []);

  const loadThemes = useCallback(async () => {
    const next = await api.themes();
    setThemes(sortThemes(next));
    if (next.length === 0) {
      setSelectedThemeId(null);
    } else if (!selectedThemeIdRef.current || !next.some((theme) => theme.id === selectedThemeIdRef.current)) {
      setSelectedThemeId(next[0].id);
    }
  }, []);

  const loadPortfolioDashboard = useCallback(async () => {
    setPortfolioDashboard(await api.portfolioDashboard());
  }, []);

  const loadOperations = useCallback(async () => {
    const [providers, deliveries, events, rebalance] = await Promise.all([
      api.marketDataProviders(),
      api.notificationHistory(),
      api.marketEvents(),
      api.rebalance(),
    ]);
    setMarketProviders(providers);
    setNotificationDeliveries(deliveries);
    setMarketEvents(events);
    setRebalanceProposal(rebalance);
  }, []);

  const loadDetails = useCallback(async (id: number, range: string, interval: string) => {
    setDetailLoading(true);
    try {
      const [
        nextCandles,
        nextSettings,
        nextBacktests,
        history,
        nextSignals,
        nextPosition,
        nextTrades,
        nextThemeNews,
        nextEvents,
        nextMemos,
        nextStrategyTunings,
      ] = await Promise.all([
        api.candles(id, range, interval),
        api.indicatorSettings(id),
        api.backtests(id),
        api.analysisHistory(id),
        api.stockSignals(id),
        api.assetPosition(id),
        api.tradeExecutions(id),
        api.stockThemeNews(id),
        api.stockEvents(id),
        api.stockMemos(id),
        api.strategyTuningHistory(id),
      ]);
      setCandles(nextCandles);
      setIndicatorSettings(nextSettings);
      setBacktests(nextBacktests);
      setAnalysis(history[0] ?? null);
      setSignalTimeline(nextSignals);
      setAssetPosition(nextPosition);
      setTradeExecutions(nextTrades);
      setStockThemeNews(nextThemeNews);
      setStockEvents(nextEvents);
      setInvestmentMemos(nextMemos);
      setStrategyTunings(nextStrategyTunings);
    } catch (cause) {
      handleError(cause);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const loadThemeHistory = useCallback(async (id: number) => {
    try {
      setThemeRuns(await api.themeHistory(id));
    } catch (cause) {
      handleError(cause);
    }
  }, []);

  useEffect(() => {
    selectedIdRef.current = selectedId;
  }, [selectedId]);

  useEffect(() => {
    selectedThemeIdRef.current = selectedThemeId;
  }, [selectedThemeId]);

  useEffect(() => {
    chartRangeRef.current = chartRange;
    chartIntervalRef.current = chartInterval;
    if (!authUser) {
      return;
    }
    if (chartPreferenceOwnerRef.current !== authUser.id) {
      return;
    }
    saveChartPreference(authUser.id, chartRange, chartInterval);
  }, [authUser, chartRange, chartInterval]);

  useEffect(() => {
    if (!authUser) {
      chartPreferenceOwnerRef.current = null;
      setChartRange(DEFAULT_CHART_RANGE);
      setChartInterval(DEFAULT_CHART_INTERVAL);
      chartRangeRef.current = DEFAULT_CHART_RANGE;
      chartIntervalRef.current = DEFAULT_CHART_INTERVAL;
      return;
    }
    const preference = loadChartPreference(authUser.id);
    chartPreferenceOwnerRef.current = authUser.id;
    setChartRange(preference.range);
    setChartInterval(preference.interval);
    chartRangeRef.current = preference.range;
    chartIntervalRef.current = preference.interval;
  }, [authUser?.id]);

  useEffect(() => {
    let active = true;
    api.me()
      .then((user) => {
        if (active) {
          setAuthUser(user);
          setAuthError(null);
        }
      })
      .catch((cause) => {
        if (!active) {
          return;
        }
        if (cause instanceof ApiError && cause.status === 401) {
          setAuthUser(null);
          return;
        }
        setAuthError(cause instanceof Error ? humanizeErrorMessage(cause.message) : '로그인 상태를 확인하지 못했습니다.');
      })
      .finally(() => {
        if (active) {
          setAuthLoading(false);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!authUser) {
      return;
    }
    setLoading(true);
    Promise.all([loadStocks(), loadThemes(), loadPortfolioDashboard(), loadOperations(), api.settings().then(setSystemSettings)])
      .catch(handleError)
      .finally(() => setLoading(false));
  }, [authUser, loadStocks, loadThemes, loadPortfolioDashboard, loadOperations, handleError]);

  useEffect(() => {
    if (!selectedStock) {
      setCandles([]);
      setIndicatorSettings([]);
      setBacktests([]);
      setAnalysis(null);
      setSignalTimeline([]);
      setAssetPosition(null);
      setTradeExecutions([]);
      setStockThemeNews([]);
      setStockEvents([]);
      setInvestmentMemos([]);
      setStrategyTunings([]);
      return;
    }
    void loadDetails(selectedStock.id, chartRangeRef.current, chartIntervalRef.current);
  }, [selectedStock?.id]);

  useEffect(() => {
    if (!selectedTheme) {
      setThemeRuns([]);
      return;
    }
    setThemeRuns([]);
    void loadThemeHistory(selectedTheme.id);
  }, [selectedTheme?.id, loadThemeHistory]);

  useEffect(() => {
    if (!authUser) {
      return undefined;
    }
    return connectRealtime(
      authUser.id,
      (nextAnalysis) => {
        setStocks((current) =>
          sortStocks(
            current.map((stock) =>
              stock.id === nextAnalysis.targetId
                ? {
                    ...stock,
                    lastPrice: nextAnalysis.price,
                    lastChangePercent: nextAnalysis.changePercent,
                    lastRecommendationLevel: nextAnalysis.recommendationLevel,
                    lastRecommendationAction: nextAnalysis.recommendationAction,
                    lastAnalyzedAt: nextAnalysis.analyzedAt,
                  }
                : stock,
            ),
          ),
        );
        if (selectedIdRef.current === nextAnalysis.targetId) {
          setAnalysis((current) =>
            current?.targetId === nextAnalysis.targetId && !nextAnalysis.aiInsight
              ? { ...nextAnalysis, aiInsight: current.aiInsight }
              : nextAnalysis,
          );
          setAssetPosition((current) =>
            current && nextAnalysis.assetInsight
              ? applyAssetInsight(current, nextAnalysis.assetInsight, nextAnalysis.price)
              : current,
          );
          void api
            .candles(nextAnalysis.targetId, chartRangeRef.current, chartIntervalRef.current)
            .then((nextCandles) => {
              if (selectedIdRef.current === nextAnalysis.targetId) {
                setCandles(nextCandles);
              }
            })
            .catch(handleError);
          void api
            .stockEvents(nextAnalysis.targetId)
            .then((nextEvents) => {
              if (selectedIdRef.current === nextAnalysis.targetId) {
                setStockEvents(nextEvents);
              }
            })
            .catch(handleError);
          void api
            .stockSignals(nextAnalysis.targetId)
            .then((nextSignals) => {
              if (selectedIdRef.current === nextAnalysis.targetId) {
                setSignalTimeline(nextSignals);
              }
            })
            .catch(handleError);
        }
        void api.portfolioDashboard().then(setPortfolioDashboard).catch(handleError);
        void api.rebalance().then(setRebalanceProposal).catch(handleError);
      },
      (nextRun) => {
        setThemes((current) =>
          sortThemes(
            current.map((theme) =>
              theme.id === nextRun.themeId
                ? {
                    ...theme,
                    lastSummary: nextRun.summary,
                    lastSentimentScore: nextRun.sentimentScore,
                    lastOpportunityScore: nextRun.opportunityScore,
                    lastRecommendationCount: nextRun.recommendations.length,
                    lastCollectedAt: nextRun.createdAt,
                  }
                : theme,
            ),
          ),
        );
        if (selectedThemeIdRef.current === nextRun.themeId) {
          setThemeRuns((current) => [nextRun, ...current.filter((run) => run.id !== nextRun.id)].slice(0, 20));
        }
        if (selectedIdRef.current) {
          void api.stockThemeNews(selectedIdRef.current).then(setStockThemeNews).catch(handleError);
          void api.stockEvents(selectedIdRef.current).then(setStockEvents).catch(handleError);
        }
        void api.portfolioDashboard().then(setPortfolioDashboard).catch(handleError);
        void api.marketEvents().then(setMarketEvents).catch(handleError);
        void api.rebalance().then(setRebalanceProposal).catch(handleError);
      },
      setRealtimeStatus,
    );
  }, [authUser, handleError]);

  const createStock = async (payload: StockTargetRequest) => {
    try {
      const created = await api.createStock(payload);
      setStocks((current) => sortStocks([...current, created]));
      setSelectedId(created.id);
      setError(null);
      showNotice(`${stockDisplayName(created)} 종목을 추가했습니다.`);
    } catch (cause) {
      handleError(cause);
      throw cause;
    }
  };

  const addThemeCandidate = async (candidate: ThemeStockRecommendation | CandidateInsight) => {
    const symbol = candidate.symbol?.trim();
    if (!symbol) {
      setError('추가할 후보 심볼이 없습니다.');
      return;
    }
    const existing = stocks.find((stock) => symbolKey(stock.symbol) === symbolKey(symbol));
    if (existing) {
      setSelectedId(existing.id);
      setViewMode('analysis');
      setError(null);
      return;
    }

    setAddingThemeCandidateSymbol(symbolKey(symbol));
    try {
      const created = await api.createStock({
        symbol,
        name: candidate.name ?? '',
        active: true,
        refreshIntervalSeconds: 60,
        chartRange: DEFAULT_CHART_RANGE,
        chartInterval: DEFAULT_CHART_INTERVAL,
        note: themeCandidateNote(selectedTheme?.name, candidate),
      });
      setStocks((current) => sortStocks([...current, created]));
      setSelectedId(created.id);
      setViewMode('analysis');
      await loadPortfolioDashboard();
      await loadOperations();
      setError(null);
      showNotice(`${stockDisplayName(created)} 후보를 관심종목에 추가했습니다.`);
    } catch (cause) {
      handleError(cause);
    } finally {
      setAddingThemeCandidateSymbol(null);
    }
  };

  const updateSelectedStock = async (payload: StockTargetRequest) => {
    if (!selectedStock) return;
    try {
      const updated = await api.updateStock(selectedStock.id, payload);
      setStocks((current) => sortStocks(current.map((stock) => (stock.id === updated.id ? updated : stock))));
      await loadDetails(updated.id, chartRangeRef.current, chartIntervalRef.current);
      setError(null);
    } catch (cause) {
      handleError(cause);
    }
  };

  const deleteSelectedStock = async () => {
    if (!selectedStock) return;
    const target = selectedStock;
    setConfirmRequest({
      title: '종목 삭제',
      message: `${stockDisplayName(target)} 종목과 연결된 설정을 삭제할까요?`,
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        await api.deleteStock(target.id);
        const next = stocks.filter((stock) => stock.id !== target.id);
        setStocks(next);
        setSelectedId(next[0]?.id ?? null);
        setError(null);
        showNotice(`${stockDisplayName(target)} 종목을 삭제했습니다.`);
      },
    });
  };

  const changeChart = async (range: string, interval: string) => {
    if (!selectedStock) return;
    const nextRange = isChartRange(range) ? range : DEFAULT_CHART_RANGE;
    const nextInterval = isChartInterval(interval) ? interval : DEFAULT_CHART_INTERVAL;
    setChartRange(nextRange);
    setChartInterval(nextInterval);
    chartRangeRef.current = nextRange;
    chartIntervalRef.current = nextInterval;
    setDetailLoading(true);
    try {
      setCandles(await api.candles(selectedStock.id, nextRange, nextInterval));
      setError(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setDetailLoading(false);
    }
  };

  const runAnalysis = async (includeAi: boolean) => {
    if (!selectedStock) return;
    setAnalyzing(true);
    setAnalysisRunMode(includeAi ? 'ai' : 'basic');
    try {
      const next = await api.analyze(selectedStock.id, includeAi, chartRangeRef.current, chartIntervalRef.current);
      setAnalysis(next);
      await Promise.all([
        loadStocks(),
        api.candles(selectedStock.id, chartRangeRef.current, chartIntervalRef.current).then(setCandles),
        api.assetPosition(selectedStock.id).then(setAssetPosition),
        api.stockEvents(selectedStock.id).then(setStockEvents),
        api.stockSignals(selectedStock.id).then(setSignalTimeline),
        loadPortfolioDashboard(),
        api.rebalance().then(setRebalanceProposal),
      ]);
      setError(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setAnalyzing(false);
      setAnalysisRunMode(null);
    }
  };

  const saveIndicator = async (
    setting: IndicatorSetting,
    patch: { enabled: boolean; weight: number; paramsJson: string },
  ) => {
    if (!selectedStock) return;
    setSavingIndicatorId(setting.id);
    try {
      const saved = await api.saveIndicatorSetting(selectedStock.id, {
        indicatorDefinitionId: setting.indicatorDefinitionId,
        ...patch,
      });
      setIndicatorSettings((current) => current.map((item) => (item.id === saved.id ? saved : item)));
      setError(null);
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setSavingIndicatorId(null);
    }
  };

  const toggleIndicator = async (code: string) => {
    if (!selectedStock) return;
    const setting = indicatorSettings.find((item) => indicatorCodeKey(item.code) === indicatorCodeKey(code));
    if (!setting) {
      setError('선택한 지표 설정을 찾을 수 없습니다.');
      return;
    }
    await saveIndicator(setting, {
      enabled: !setting.enabled,
      weight: setting.weight,
      paramsJson: setting.paramsJson,
    });
  };

  const runBacktest = async (payload: {
    trainStart: string;
    trainEnd: string;
    testStart: string;
    testEnd: string;
    startingCapital: number;
    feeRatePercent?: number | null;
    slippageRatePercent?: number | null;
    benchmarkSymbol?: string | null;
    includeAi: boolean;
  }) => {
    if (!selectedStock) return;
    setBacktestRunning(true);
    try {
      const result = await api.runBacktest(selectedStock.id, payload);
      setBacktests((current) => [result, ...current]);
      setError(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setBacktestRunning(false);
    }
  };

  const saveAssetPosition = async (payload: AssetPositionRequest) => {
    if (!selectedStock) return;
    setPositionSaving(true);
    try {
      const saved = await api.saveAssetPosition(selectedStock.id, payload);
      setAssetPosition(saved);
      await loadPortfolioDashboard();
      setRebalanceProposal(await api.rebalance());
      setError(null);
      showNotice('보유 자산 정보를 저장했습니다.');
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setPositionSaving(false);
    }
  };

  const deleteAssetPosition = async () => {
    if (!selectedStock) return;
    const target = selectedStock;
    setConfirmRequest({
      title: '보유 자산 삭제',
      message: `${stockDisplayName(target)} 보유 수량, 평균단가, 리스크 기준을 삭제할까요?`,
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        setPositionSaving(true);
        try {
          await api.deleteAssetPosition(target.id);
          setAssetPosition(await api.assetPosition(target.id));
          await loadPortfolioDashboard();
          setRebalanceProposal(await api.rebalance());
          setError(null);
          showNotice('보유 자산 정보를 삭제했습니다.');
        } finally {
          setPositionSaving(false);
        }
      },
    });
  };

  const createTradeExecution = async (payload: TradeExecutionRequest) => {
    if (!selectedStock) return;
    setTradeSaving(true);
    try {
      const created = await api.createTradeExecution(selectedStock.id, payload);
      setTradeExecutions((current) => [created, ...current.filter((item) => item.id !== created.id)]);
      await Promise.all([
        api.assetPosition(selectedStock.id).then(setAssetPosition),
        loadStocks(),
        loadPortfolioDashboard(),
        api.rebalance().then(setRebalanceProposal),
      ]);
      setError(null);
      showNotice(`${created.action === 'SELL' ? '매도' : '매수'} 체결을 기록했습니다.`);
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setTradeSaving(false);
    }
  };

  const deleteTradeExecution = async (tradeId: number) => {
    if (!selectedStock) return;
    const target = selectedStock;
    const trade = tradeExecutions.find((item) => item.id === tradeId);
    setConfirmRequest({
      title: '거래 로그 삭제',
      message: trade ? `${trade.action} ${formatQuantity(trade.quantity)}주 체결 기록을 삭제할까요?` : '선택한 거래 로그를 삭제할까요?',
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        setTradeSaving(true);
        try {
          await api.deleteTradeExecution(target.id, tradeId);
          setTradeExecutions(await api.tradeExecutions(target.id));
          setAssetPosition(await api.assetPosition(target.id));
          await loadStocks();
          await loadPortfolioDashboard();
          setRebalanceProposal(await api.rebalance());
          setError(null);
          showNotice('거래 로그를 삭제하고 포지션을 재계산했습니다.');
        } finally {
          setTradeSaving(false);
        }
      },
    });
  };

  const createMemo = async (payload: InvestmentMemoRequest) => {
    if (!selectedStock) return;
    setMemoSaving(true);
    try {
      const created = await api.createMemo(selectedStock.id, payload);
      setInvestmentMemos((current) => [created, ...current]);
      setStockEvents(await api.stockEvents(selectedStock.id));
      setMarketEvents(await api.marketEvents());
      setError(null);
      showNotice('투자 메모를 추가했습니다.');
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setMemoSaving(false);
    }
  };

  const updateMemo = async (memoId: number, payload: InvestmentMemoRequest) => {
    if (!selectedStock) return;
    setMemoSaving(true);
    try {
      const updated = await api.updateMemo(selectedStock.id, memoId, payload);
      setInvestmentMemos((current) => current.map((memo) => (memo.id === updated.id ? updated : memo)));
      setStockEvents(await api.stockEvents(selectedStock.id));
      setMarketEvents(await api.marketEvents());
      setError(null);
      showNotice('투자 메모를 저장했습니다.');
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setMemoSaving(false);
    }
  };

  const deleteMemo = async (memoId: number) => {
    if (!selectedStock) return;
    const target = selectedStock;
    const memo = investmentMemos.find((item) => item.id === memoId);
    setConfirmRequest({
      title: '투자 메모 삭제',
      message: memo ? `"${memo.title}" 메모를 삭제할까요?` : '선택한 투자 메모를 삭제할까요?',
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        setMemoSaving(true);
        try {
          await api.deleteMemo(target.id, memoId);
          setInvestmentMemos((current) => current.filter((item) => item.id !== memoId));
          setStockEvents(await api.stockEvents(target.id));
          setMarketEvents(await api.marketEvents());
          setError(null);
          showNotice('투자 메모를 삭제했습니다.');
        } finally {
          setMemoSaving(false);
        }
      },
    });
  };

  const reviewMemo = async (memoId: number, includeAi: boolean) => {
    if (!selectedStock) return;
    setMemoSaving(true);
    try {
      const updated = await api.reviewMemo(selectedStock.id, memoId, includeAi);
      setInvestmentMemos((current) => current.map((memo) => (memo.id === updated.id ? updated : memo)));
      setError(null);
      showNotice('투자 메모 복기를 업데이트했습니다.');
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setMemoSaving(false);
    }
  };

  const saveSystemSetting = async (key: string, value: string, description?: string | null) => {
    try {
      const saved = await api.saveSetting(key, value, description);
      setSystemSettings((current) => current.map((setting) => (setting.key === saved.key ? saved : setting)));
      setError(null);
      showNotice(`${key} 설정을 저장했습니다.`);
    } catch (cause) {
      handleError(cause);
      throw cause;
    }
  };

  const createTheme = async (payload: ThemeWatchRequest) => {
    setThemeSaving(true);
    try {
      const created = await api.createTheme(payload);
      setThemes((current) => sortThemes([...current, created]));
      setSelectedThemeId(created.id);
      setThemeRuns([]);
      setError(null);
      showNotice(`${created.name} 테마를 추가했습니다.`);
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setThemeSaving(false);
    }
  };

  const updateTheme = async (id: number, payload: ThemeWatchRequest) => {
    setThemeSaving(true);
    try {
      const updated = await api.updateTheme(id, payload);
      setThemes((current) => sortThemes(current.map((theme) => (theme.id === updated.id ? updated : theme))));
      setError(null);
      showNotice(`${updated.name} 테마를 저장했습니다.`);
    } catch (cause) {
      handleError(cause);
      throw cause;
    } finally {
      setThemeSaving(false);
    }
  };

  const deleteTheme = async (id: number) => {
    const target = themes.find((theme) => theme.id === id);
    setConfirmRequest({
      title: '테마 삭제',
      message: `${target?.name ?? '선택한'} 테마와 리서치 설정을 삭제할까요?`,
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        setThemeSaving(true);
        try {
          await api.deleteTheme(id);
          const next = themes.filter((theme) => theme.id !== id);
          setThemes(sortThemes(next));
          setSelectedThemeId(next[0]?.id ?? null);
          setThemeRuns([]);
          setError(null);
          showNotice(`${target?.name ?? '선택한'} 테마를 삭제했습니다.`);
        } finally {
          setThemeSaving(false);
        }
      },
    });
  };

  const analyzeTheme = async (id: number, includeAi: boolean) => {
    setThemeRunning(true);
    setThemeRunMode(includeAi ? 'ai' : 'collect');
    try {
      const run = await api.analyzeTheme(id, includeAi);
      setThemeRuns((current) => [run, ...current.filter((item) => item.id !== run.id)].slice(0, 20));
      setThemes((current) =>
        sortThemes(
          current.map((theme) =>
            theme.id === run.themeId
              ? {
                  ...theme,
                  lastSummary: run.summary,
                  lastSentimentScore: run.sentimentScore,
                  lastOpportunityScore: run.opportunityScore,
                  lastRecommendationCount: run.recommendations.length,
                  lastCollectedAt: run.createdAt,
                }
              : theme,
          ),
        ),
      );
      await loadPortfolioDashboard();
      await loadOperations();
      setError(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setThemeRunning(false);
      setThemeRunMode(null);
    }
  };

  const performNotificationDispatch = async (dryRun: boolean) => {
    setNotificationBusy(true);
    try {
      const result = await api.dispatchNotifications(dryRun);
      setNotificationResult(result);
      setNotificationDeliveries(await api.notificationHistory());
      setError(null);
      showNotice(
        dryRun
          ? `알림 리허설 완료: 대상 ${result.considered}개, 보류 ${result.skipped}개`
          : `알림 발송 완료: 성공 ${result.delivered}건, 실패 ${result.failed}건`,
        dryRun ? 'info' : 'success',
      );
    } catch (cause) {
      handleError(cause);
    } finally {
      setNotificationBusy(false);
    }
  };

  const dispatchNotifications = async (dryRun: boolean) => {
    if (dryRun) {
      await performNotificationDispatch(true);
      return;
    }
    setConfirmRequest({
      title: '외부 알림 발송',
      message: '현재 알림 조건에 맞는 항목을 실제 Webhook 채널로 발송할까요?',
      confirmLabel: '발송',
      onConfirm: () => performNotificationDispatch(false),
    });
  };

  const refreshCalendar = async (includeAi: boolean) => {
    if (!selectedStock) return;
    setCalendarRefreshing(true);
    try {
      await api.refreshStockCalendar(selectedStock.id, includeAi);
      setMarketEvents(await api.marketEvents());
      setStockEvents(await api.stockEvents(selectedStock.id));
      setError(null);
      showNotice('이벤트 캘린더를 갱신했습니다.');
    } catch (cause) {
      handleError(cause);
    } finally {
      setCalendarRefreshing(false);
    }
  };

  const deleteMarketEvent = async (eventId: number) => {
    const event = marketEvents.find((item) => item.id === eventId);
    setConfirmRequest({
      title: '이벤트 삭제',
      message: event ? `"${event.title}" 이벤트를 삭제할까요?` : '선택한 이벤트를 삭제할까요?',
      confirmLabel: '삭제',
      tone: 'danger',
      onConfirm: async () => {
        await api.deleteMarketEvent(eventId);
        setMarketEvents((current) => current.filter((item) => item.id !== eventId));
        if (selectedStock) {
          setStockEvents(await api.stockEvents(selectedStock.id));
        }
        setError(null);
        showNotice('이벤트를 삭제했습니다.');
      },
    });
  };

  const suggestStrategyTuning = async (includeAi: boolean) => {
    if (!selectedStock) return;
    setStrategyTuningRunning(true);
    try {
      const run = await api.suggestStrategyTuning(selectedStock.id, includeAi);
      setStrategyTunings((current) => [run, ...current.filter((item) => item.id !== run.id)].slice(0, 10));
      setError(null);
    } catch (cause) {
      handleError(cause);
    } finally {
      setStrategyTuningRunning(false);
    }
  };

  const applyStrategyTuning = async (runId: number) => {
    if (!selectedStock) return;
    setApplyingStrategyTuningId(runId);
    try {
      const run = await api.applyStrategyTuning(selectedStock.id, runId);
      setStrategyTunings((current) => current.map((item) => (item.id === run.id ? run : item)));
      setIndicatorSettings(await api.indicatorSettings(selectedStock.id));
      setError(null);
      showNotice('전략 튜닝 제안을 적용했습니다.');
    } catch (cause) {
      handleError(cause);
    } finally {
      setApplyingStrategyTuningId(null);
    }
  };

  const updateActionItem = async (id: number, payload: AlertActionItemRequest) => {
    try {
      await api.updateActionItem(id, payload);
      await loadPortfolioDashboard();
      setError(null);
      showNotice('액션 큐 상태를 업데이트했습니다.', payload.status === 'DONE' ? 'success' : 'info');
    } catch (cause) {
      handleError(cause);
    }
  };

  const submitAuth = async (payload: AuthRequest) => {
    setAuthBusy(true);
    setAuthError(null);
    try {
      const user = authMode === 'register' ? await api.register(payload) : await api.login(payload);
      resetPersonalState();
      setAuthUser(user);
      setError(null);
      showNotice(`${user.displayName}님, 환영합니다.`);
    } catch (cause) {
      setAuthError(cause instanceof Error ? humanizeErrorMessage(cause.message) : '로그인 처리 중 오류가 발생했습니다.');
    } finally {
      setAuthBusy(false);
    }
  };

  const logout = async () => {
    setAuthBusy(true);
    try {
      await api.logout();
    } catch {
      // Local session state is cleared even when the server session has already expired.
    } finally {
      resetPersonalState();
      setAuthUser(null);
      setAuthBusy(false);
      setAuthMode('login');
    }
  };

  const goHome = () => {
    setViewMode(HOME_VIEW_MODE);
  };

  const selectSymbolForAnalysis = (symbol: string) => {
    const match = stocks.find((stock) => symbolKey(stock.symbol) === symbolKey(symbol));
    if (match) {
      setSelectedId(match.id);
      setViewMode('analysis');
    }
  };

  const refreshSelectedCalendar = async () => {
    if (!selectedStock) {
      setViewMode('analysis');
      return;
    }
    await refreshCalendar(true);
  };

  const showNotificationAvailableNotice = useCallback((count: number) => {
    const visibleCount = Math.max(count, 1);
    showNotice(
      visibleCount > 1
        ? `확인할 알림 ${visibleCount.toLocaleString()}개가 있습니다.`
        : '확인할 알림이 있습니다.',
      'info',
    );
  }, [showNotice]);

  const targetList = (variant?: 'rail') => (
    <TargetList
      stocks={stocks}
      selectedId={selectedId}
      loading={loading}
      onSelect={setSelectedId}
      onCreate={createStock}
      variant={variant}
    />
  );

  const workspaceClassName =
    viewMode === 'analysis'
      ? 'workspace analysis-workspace'
      : viewMode === 'backtest'
        ? 'workspace backtest-workspace'
        : viewMode === 'settings'
          ? 'workspace config-workspace'
          : 'workspace';
  const mainClassName =
    viewMode === 'dashboard'
      ? 'dashboard-shell'
      : viewMode === 'overview'
        ? 'overview-shell'
        : viewMode === 'themes'
          ? 'theme-shell'
          : viewMode === 'settings'
            ? 'settings-shell'
          : 'layout';

  if (authLoading) {
    return <AuthLoadingScreen />;
  }

  if (!authUser) {
    return (
      <AuthScreen
        mode={authMode}
        busy={authBusy}
        error={authError}
        onModeChange={setAuthMode}
        onSubmit={submitAuth}
      />
    );
  }

  return (
    <div className="app-shell">
      <header className="app-header">
        <div className="header-primary">
          <a
            href="/"
            className="brand-lockup brand-home"
            onClick={(event) => {
              event.preventDefault();
              goHome();
            }}
            aria-label="홈으로 이동"
          >
            <span className="brand-mark">
              <RadioTower size={22} />
            </span>
            <span className="brand-copy">
              <h1>Stock Watcher</h1>
            </span>
          </a>
          <MainTabs viewMode={viewMode} onChange={setViewMode} />
        </div>
        <div className="header-status">
          <NotificationCenter
            storageScope={String(authUser.id)}
            dashboard={portfolioDashboard}
            stocks={stocks}
            providers={marketProviders}
            events={marketEvents}
            rebalance={rebalanceProposal}
            symbolDisplayLookup={symbolDisplayLookup}
            addingSymbol={addingThemeCandidateSymbol}
            systemError={systemErrorMessage}
            onSelectSymbol={selectSymbolForAnalysis}
            onAddCandidate={addThemeCandidate}
            onRefreshSelectedCalendar={refreshSelectedCalendar}
            onDismissSystemError={() => setError(null)}
            onUpdateActionItem={updateActionItem}
            onNotificationAvailable={showNotificationAvailableNotice}
          />
          <span className={`status-pill realtime ${realtimeStatus}`}>
            {realtimeStatus === 'connecting' ? <RefreshCw className="spin" size={16} /> : realtimeStatus === 'error' ? <AlertCircle size={16} /> : <Wifi size={16} />}
            {realtimeStatusLabel(realtimeStatus)}
          </span>
          <span className="status-pill">
            <Gauge size={16} />
            {stocks.length} 종목
          </span>
          <span className="status-pill user-session">
            <UserRound size={16} />
            {authUser.displayName}
          </span>
          <Button type="button" variant="secondary" size="icon" aria-label="로그아웃" disabled={authBusy} onClick={logout}>
            <LogOut size={16} />
          </Button>
        </div>
      </header>

      {notice && (
        <div className={`notice-banner ${notice.tone} ${notice.closing ? 'is-closing' : ''}`} role="status" aria-live="polite">
          <span>{notice.message}</span>
          <button type="button" onClick={dismissNotice}>
            닫기
          </button>
        </div>
      )}

      <main className={mainClassName}>
        {viewMode === 'dashboard' ? (
          <div className="workspace dashboard-workspace">
            <PortfolioDashboardPanel
              dashboard={portfolioDashboard}
              symbolDisplayLookup={symbolDisplayLookup}
              addingSymbol={addingThemeCandidateSymbol}
              onAddCandidate={addThemeCandidate}
            />
            <OperationsPanel
              stock={selectedStock}
              symbolDisplayLookup={symbolDisplayLookup}
              providers={marketProviders}
              deliveries={notificationDeliveries}
              dispatchResult={notificationResult}
              rebalance={rebalanceProposal}
              events={marketEvents}
              busy={notificationBusy}
              calendarBusy={calendarRefreshing}
              onDispatch={dispatchNotifications}
              onRefreshCalendar={refreshCalendar}
              onDeleteEvent={deleteMarketEvent}
            />
          </div>
        ) : viewMode === 'overview' ? (
          <div className="workspace overview-workspace">
            {targetList('rail')}
            <FocusHeader stock={selectedStock} analysis={analysis} indicators={activeIndicatorCount} />
            <div className="overview-stage">
              <ChartPanel
                stock={selectedStock}
                candles={candles}
                range={chartRange}
                interval={chartInterval}
                loading={detailLoading}
                analysis={analysis}
                assetPosition={assetPosition}
                backtests={backtests}
                indicatorSettings={indicatorSettings}
                events={stockEvents}
                savingIndicatorId={savingIndicatorId}
                onChange={changeChart}
                onToggleIndicator={toggleIndicator}
              />
              <QuickDecisionPanel
                stock={selectedStock}
                analysis={analysis}
                position={assetPosition}
                articles={stockThemeNews}
                events={stockEvents}
                rebalance={rebalanceProposal}
                loading={analyzing}
                runMode={analysisRunMode}
                onAnalyze={runAnalysis}
              />
            </div>
          </div>
        ) : viewMode === 'themes' ? (
          <div className="workspace theme-workspace">
            <ThemeResearchPanel
              themes={themes}
              selectedId={selectedThemeId}
              runs={themeRuns}
              loading={loading}
              running={themeRunning}
              runMode={themeRunMode}
              saving={themeSaving}
              registeredSymbols={stocks.map((stock) => stock.symbol)}
              symbolDisplayLookup={symbolDisplayLookup}
              addingCandidateSymbol={addingThemeCandidateSymbol}
              onSelect={setSelectedThemeId}
              onCreate={createTheme}
              onUpdate={updateTheme}
              onDelete={deleteTheme}
              onAnalyze={analyzeTheme}
              onAddCandidate={addThemeCandidate}
            />
          </div>
        ) : (
          <>
            {viewMode !== 'settings' && targetList()}
            <div className={workspaceClassName}>
              {viewMode === 'analysis' && (
                <>
                  <DecisionStrip stock={selectedStock} analysis={analysis} indicators={activeIndicatorCount} />
                  <div className="analysis-stage">
                    <ChartPanel
                      stock={selectedStock}
                      candles={candles}
                      range={chartRange}
                      interval={chartInterval}
                      loading={detailLoading}
                      analysis={analysis}
                      assetPosition={assetPosition}
                      backtests={backtests}
                      indicatorSettings={indicatorSettings}
                      events={stockEvents}
                      savingIndicatorId={savingIndicatorId}
                      onChange={changeChart}
                      onToggleIndicator={toggleIndicator}
                    />
                    <div className="workspace-scroll">
                      <AnalysisPanel
                        stock={selectedStock}
                        analysis={analysis}
                        indicatorSettings={indicatorSettings}
                        loading={analyzing}
                        runMode={analysisRunMode}
                        savingIndicatorId={savingIndicatorId}
                        onAnalyze={runAnalysis}
                        onToggleIndicator={toggleIndicator}
                      />
                      <SignalConflictPanel
                        stock={selectedStock}
                        analysis={analysis}
                        position={assetPosition}
                        articles={stockThemeNews}
                        events={stockEvents}
                        loading={analyzing}
                        onAnalyzeAi={() => runAnalysis(true)}
                      />
                      <SignalTimelinePanel stock={selectedStock} items={signalTimeline} loading={detailLoading || analyzing} />
                      <ReasonComparisonPanel analysis={analysis} position={assetPosition} articles={stockThemeNews} />
                      <StockNewsPanel stock={selectedStock} articles={stockThemeNews} />
                      <InvestmentMemoPanel
                        stock={selectedStock}
                        memos={investmentMemos}
                        articles={stockThemeNews}
                        saving={memoSaving}
                        onCreate={createMemo}
                        onUpdate={updateMemo}
                        onDelete={deleteMemo}
                        onReview={reviewMemo}
                      />
                      <TradeExecutionPanel
                        stock={selectedStock}
                        trades={tradeExecutions}
                        currentPrice={analysis?.price ?? assetPosition?.currentPrice ?? selectedStock?.lastPrice}
                        saving={tradeSaving}
                        onCreate={createTradeExecution}
                        onDelete={deleteTradeExecution}
                      />
                      <AssetPositionPanel stock={selectedStock} position={assetPosition} />
                    </div>
                  </div>
                </>
              )}

              {viewMode === 'backtest' && (
                <>
                  <DecisionStrip stock={selectedStock} analysis={analysis} indicators={activeIndicatorCount} />
                  <div className="workspace-scroll">
                    <StrategyTuningPanel
                      runs={strategyTunings}
                      running={strategyTuningRunning}
                      applyingId={applyingStrategyTuningId}
                      onSuggest={suggestStrategyTuning}
                      onApply={applyStrategyTuning}
                    />
                    <BacktestPanel runs={backtests} running={backtestRunning} onRun={runBacktest} />
                  </div>
                </>
              )}

              {viewMode === 'settings' && (
                <>
                  <Tabs value={configTab} onValueChange={(value) => setConfigTab(value as ConfigTab)}>
                    <TabsList className="tabs config-tabs" aria-label="설정 메뉴">
                      <TabsTrigger value="target">종목 정보</TabsTrigger>
                      <TabsTrigger value="assets">보유 자산</TabsTrigger>
                      <TabsTrigger value="tools">분석 도구</TabsTrigger>
                      <TabsTrigger value="system">시스템</TabsTrigger>
                    </TabsList>
                  </Tabs>

                  <div className="workspace-scroll">
                    {configTab === 'target' && (
                      <section className="panel">
                        <div className="panel-heading">
                          <div>
                            <p className="eyebrow">Target Config</p>
                            <h2>종목 정보</h2>
                          </div>
                        </div>
                        {selectedStock ? (
                          <StockForm stock={selectedStock} onSubmit={updateSelectedStock} onDelete={deleteSelectedStock} />
                        ) : (
                          <div className="empty-state">
                            <p>종목을 선택한 뒤 종목 정보를 수정할 수 있습니다.</p>
                            <Button type="button" variant="secondary" onClick={() => setViewMode('overview')}>
                              트레이딩으로 이동
                            </Button>
                          </div>
                        )}
                      </section>
                    )}

                    {configTab === 'assets' && (
                      <AssetPositionPanel
                        stock={selectedStock}
                        position={assetPosition}
                        saving={positionSaving}
                        editable
                        onSave={saveAssetPosition}
                        onDelete={deleteAssetPosition}
                      />
                    )}
                    {configTab === 'tools' && (
                      <IndicatorSettings settings={indicatorSettings} savingId={savingIndicatorId} onSave={saveIndicator} />
                    )}
                    {configTab === 'system' && (
                      <SettingsPanel settings={systemSettings} onSave={saveSystemSetting} />
                    )}
                  </div>
                </>
              )}
            </div>
          </>
        )}
      </main>
      <ConfirmDialog
        request={confirmRequest}
        busy={confirmBusy}
        onCancel={() => {
          if (!confirmBusy) setConfirmRequest(null);
        }}
        onConfirm={runConfirm}
      />
      <AportalWidget />
    </div>
  );
}

function MainTabs({ viewMode, onChange }: { viewMode: ViewMode; onChange: (mode: ViewMode) => void }) {
  return (
    <Tabs className="main-nav" value={viewMode} onValueChange={(value) => onChange(value as ViewMode)}>
      <TabsList className="main-tabs" aria-label="주요 메뉴">
        <TabsTrigger value="dashboard">
          <Gauge size={16} />
          대시보드
        </TabsTrigger>
        <TabsTrigger value="overview">
          <Crosshair size={16} />
          트레이딩
        </TabsTrigger>
        <TabsTrigger value="analysis">
          <SlidersHorizontal size={16} />
          상세 분석
        </TabsTrigger>
        <TabsTrigger value="themes">
          <Newspaper size={16} />
          리서치
        </TabsTrigger>
        <TabsTrigger value="backtest">
          <BrainCircuit size={16} />
          시뮬레이션
        </TabsTrigger>
        <TabsTrigger value="settings">
          <UserCog size={16} />
          설정
        </TabsTrigger>
      </TabsList>
    </Tabs>
  );
}

function AuthLoadingScreen() {
  return (
    <div className="auth-shell">
      <div className="auth-panel auth-loading">
        <span className="brand-mark">
          <RadioTower size={22} />
        </span>
        <strong>Stock Watcher</strong>
        <RefreshCw className="spin" size={18} />
      </div>
    </div>
  );
}

function AuthScreen({
  mode,
  busy,
  error,
  onModeChange,
  onSubmit,
}: {
  mode: 'login' | 'register';
  busy: boolean;
  error?: string | null;
  onModeChange: (mode: 'login' | 'register') => void;
  onSubmit: (payload: AuthRequest) => Promise<void>;
}) {
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void onSubmit({
      username,
      password,
      displayName: mode === 'register' ? displayName : undefined,
    });
  };

  return (
    <div className="auth-shell">
      <form className="auth-panel" onSubmit={submit}>
        <div className="auth-brand">
          <span className="brand-mark">
            <RadioTower size={22} />
          </span>
          <div>
            <p className="eyebrow">Personal Workspace</p>
            <h1>Stock Watcher</h1>
          </div>
        </div>

        <div className="auth-toggle" role="tablist" aria-label="인증 모드">
          <button
            type="button"
            className={mode === 'login' ? 'active' : ''}
            role="tab"
            aria-selected={mode === 'login'}
            onClick={() => onModeChange('login')}
          >
            로그인
          </button>
          <button
            type="button"
            className={mode === 'register' ? 'active' : ''}
            role="tab"
            aria-selected={mode === 'register'}
            onClick={() => onModeChange('register')}
          >
            가입
          </button>
        </div>

        <label className="auth-field">
          <span>아이디</span>
          <input
            value={username}
            autoComplete="username"
            required
            minLength={3}
            maxLength={80}
            placeholder="name@example.com"
            onChange={(event) => setUsername(event.target.value)}
          />
        </label>

        {mode === 'register' && (
          <label className="auth-field">
            <span>표시 이름</span>
            <input
              value={displayName}
              autoComplete="name"
              maxLength={120}
              placeholder="홍길동"
              onChange={(event) => setDisplayName(event.target.value)}
            />
          </label>
        )}

        <label className="auth-field">
          <span>비밀번호</span>
          <input
            value={password}
            type="password"
            autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
            required
            minLength={4}
            maxLength={120}
            placeholder="4자 이상"
            onChange={(event) => setPassword(event.target.value)}
          />
        </label>

        {error && (
          <div className="auth-error" role="alert">
            <AlertCircle size={15} />
            <span>{error}</span>
          </div>
        )}

        <Button type="submit" disabled={busy || !username.trim() || password.length < 4}>
          {busy ? <RefreshCw className="spin" size={16} /> : mode === 'register' ? <UserRound size={16} /> : <Shield size={16} />}
          {busy ? '처리 중' : mode === 'register' ? '개인 워크스페이스 만들기' : '로그인'}
        </Button>
      </form>
    </div>
  );
}

function FocusHeader({
  stock,
  analysis,
  indicators,
}: {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  indicators: number;
}) {
  const level = analysis?.recommendationLevel ?? stock?.lastRecommendationLevel ?? 3;
  const action = analysis?.tradePlan?.nowActionLabel ?? actionLabel(analysis?.recommendationAction ?? stock?.lastRecommendationAction ?? 'HOLD');
  const price = analysis?.price ?? stock?.lastPrice;
  const change = analysis?.changePercent ?? stock?.lastChangePercent;

  return (
    <section className="focus-header">
      <div className="focus-identity">
        <span className={`level level-${level}`}>{level || '-'}</span>
        <div>
          <p className="eyebrow">{stockSecondaryLabel(stock, 'Selected')}</p>
          <h2>{stockDisplayName(stock)}</h2>
          <strong className="hero-price">{formatNumber(price, stock?.currency)}</strong>
          <span className={change && change < 0 ? 'hero-change down' : 'hero-change'}>
            오늘 변동률 {formatPercent(change)}
          </span>
        </div>
      </div>

      <div className="focus-stats">
        <StripMetric label="지금 판단" value={action} />
        <StripMetric label="신호 단계" value={`${level || '-'}단계`} />
        <StripMetric label="분석 도구" value={`${indicators || 0}개`} />
        <StripMetric label="갱신 주기" value={stock ? `${stock.refreshIntervalSeconds}초` : '-'} />
      </div>
    </section>
  );
}

function QuickDecisionPanel({
  stock,
  analysis,
  position,
  articles,
  events,
  rebalance,
  loading,
  runMode,
  onAnalyze,
}: {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  position?: AssetPosition | null;
  articles?: ThemeNewsItem[];
  events?: ChartEvent[];
  rebalance?: RebalanceProposal | null;
  loading: boolean;
  runMode?: AnalysisRunMode | null;
  onAnalyze: (includeAi: boolean) => Promise<void>;
}) {
  const plan = analysis?.tradePlan;
  const basicBusy = loading && runMode !== 'ai';
  const aiBusy = loading && runMode === 'ai';

  return (
    <section className="panel quick-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Buy / Sell Signal</p>
          <h2>매수·매도 신호</h2>
        </div>
        <div className="button-row">
          <Button type="button" variant="secondary" disabled={!stock || loading} onClick={() => onAnalyze(false)}>
            <RefreshCw className={basicBusy ? 'spin' : undefined} size={16} />
            {basicBusy ? '갱신 중' : '갱신'}
          </Button>
          <Button type="button" disabled={!stock || loading} onClick={() => onAnalyze(true)}>
            {aiBusy ? <RefreshCw className="spin" size={16} /> : <Bot size={16} />}
            {aiBusy ? 'AI 분석 중' : 'AI'}
          </Button>
        </div>
      </div>

      {analysis && plan ? (
        <div className="quick-panel-scroll">
          <div className={`signal-ticket action-${plan.nowAction.toLowerCase()}`}>
            <div className="quick-decision">
              <span>지금은</span>
              <strong>{plan.nowActionLabel}</strong>
              <p>{plan.marketBias} · 신뢰도 {formatPercent(analysis.confidence * 100)}</p>
            </div>

            <div className="quick-price-grid">
              <QuickMetric label="현재가" value={formatNumber(analysis.price)} />
              <QuickMetric label="진입" value={formatRange(plan.entryFrom, plan.entryTo)} />
              <QuickMetric label="손절" value={formatNumber(plan.stopLoss)} tone="danger" />
              <QuickMetric label="익절" value={formatNumber(plan.takeProfit1)} tone="positive" />
            </div>
          </div>

          <QuickAssetCard stock={stock} position={position} analysis={analysis} />

          <SignalConflictPanel
            compact
            stock={stock}
            analysis={analysis}
            position={position}
            articles={articles}
            events={events}
            loading={loading}
            onAnalyzeAi={() => onAnalyze(true)}
          />

          <OrderSimulatorPanel compact stock={stock} analysis={analysis} position={position} rebalance={rebalance} />

          <AiBriefCard insight={analysis.aiInsight} loading={loading} onGenerate={() => onAnalyze(true)} />

          <div className="quick-timing">
            <div>
              <Crosshair size={16} />
              <span>{plan.buyTiming}</span>
            </div>
            <div>
              <Shield size={16} />
              <span>{plan.sellTiming}</span>
            </div>
            <div>
              <Target size={16} />
              <span>{plan.invalidation}</span>
            </div>
          </div>
        </div>
      ) : (
        <div className="empty-state">
          <p>종목을 선택하고 갱신하면 매수·매도 신호가 표시됩니다.</p>
        </div>
      )}
    </section>
  );
}

function AiBriefCard({
  insight,
  loading,
  onGenerate,
}: {
  insight?: string | null;
  loading: boolean;
  onGenerate: () => Promise<void>;
}) {
  const unavailableMessage = aiUnavailableMessage(insight);
  const hasInsight = Boolean(insight?.trim()) && !unavailableMessage;

  if (!hasInsight) {
    return (
      <div className="ai-brief-empty">
        <div>
          <span className="ai-brief-icon">
            <Bot size={16} />
          </span>
          <div>
            <strong>{unavailableMessage ? 'LLM 연결 대기' : 'AI 투자 브리프'}</strong>
            <p>
              {unavailableMessage ??
                'LLM으로 매수 조건, 반대 시나리오, 리스크 체크를 구조화합니다.'}
            </p>
          </div>
        </div>
        <Button type="button" variant="secondary" disabled={loading} onClick={onGenerate}>
          {loading ? <RefreshCw className="spin" size={16} /> : <Bot size={16} />}
          {loading ? '생성 중' : '브리프 생성'}
        </Button>
      </div>
    );
  }

  return (
    <div className="ai-brief">
      <div className="ai-brief-head">
        <span className="ai-brief-icon">
          <Bot size={16} />
        </span>
        <div>
          <p className="eyebrow">LLM Brief</p>
          <h3>AI 투자 브리프</h3>
        </div>
      </div>

      <div className="ai-brief-markdown">
        <MarkdownText value={insight} compact />
      </div>
    </div>
  );
}

function aiUnavailableMessage(insight?: string | null) {
  if (!insight) {
    return null;
  }
  if (insight.startsWith('AI 연결 실패') || insight.startsWith('AI 설정') || insight.startsWith('AI 응답')) {
    return insight;
  }
  return null;
}

function QuickMetric({
  label,
  value,
  tone,
}: {
  label: string;
  value: string;
  tone?: 'danger' | 'positive';
}) {
  return (
    <div className={`quick-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function QuickAssetCard({
  stock,
  position,
  analysis,
}: {
  stock?: StockTarget | null;
  position?: AssetPosition | null;
  analysis?: AnalysisResponse | null;
}) {
  const insight = analysis?.assetInsight;
  const hasPosition = Boolean(insight?.hasPosition ?? position?.hasPosition);
  const signal = insight?.actionLabel ?? position?.managementSignal ?? '보유 없음';
  const summary = insight?.summary ?? position?.managementSummary ?? '수량과 평균단가를 등록하면 보유 기준 판단이 표시됩니다.';
  const profitAmount = insight?.unrealizedProfitAmount ?? position?.unrealizedProfitAmount;
  const profitPercent = insight?.unrealizedProfitPercent ?? position?.unrealizedProfitPercent;
  const quantity = insight?.quantity ?? position?.quantity;
  const averagePrice = insight?.averagePrice ?? position?.averagePrice;
  const risk = insight?.riskLevel ?? position?.positionStatus ?? '-';

  if (!hasPosition) {
    return null;
  }

  return (
    <div className="quick-asset-card">
      <div className="quick-asset-head">
        <div>
          <span>보유 자산</span>
          <strong>{signal}</strong>
        </div>
        <b className={Number(profitAmount ?? 0) < 0 ? 'down' : 'up'}>
          {formatSignedNumber(profitAmount, stock?.currency)}
        </b>
      </div>
      <div className="quick-asset-summary">
        <MarkdownText value={summary} compact />
      </div>
      <div className="quick-asset-metrics">
        <QuickMetric label="수량" value={quantity == null ? '-' : quantity.toLocaleString(undefined, { maximumFractionDigits: 6 })} />
        <QuickMetric label="평균단가" value={formatNumber(averagePrice, stock?.currency)} />
        <QuickMetric label="손익률" value={formatSignedPercent(profitPercent)} />
        <QuickMetric label="리스크" value={risk} />
      </div>
    </div>
  );
}

function sortStocks(stocks: StockTarget[]) {
  return [...stocks].sort((left, right) => {
    const nameComparison = stockDisplayName(left, '').localeCompare(stockDisplayName(right, ''));
    return nameComparison || left.symbol.localeCompare(right.symbol);
  });
}

function loadChartPreference(userId?: number) {
  if (typeof window === 'undefined') {
    return { range: DEFAULT_CHART_RANGE, interval: DEFAULT_CHART_INTERVAL };
  }
  try {
    const raw = userId == null ? null : window.localStorage.getItem(chartPreferenceStorageKey(userId));
    const parsed = raw ? (JSON.parse(raw) as { range?: string; interval?: string }) : null;
    return {
      range: isChartRange(parsed?.range) ? parsed.range : DEFAULT_CHART_RANGE,
      interval: isChartInterval(parsed?.interval) ? parsed.interval : DEFAULT_CHART_INTERVAL,
    };
  } catch {
    return { range: DEFAULT_CHART_RANGE, interval: DEFAULT_CHART_INTERVAL };
  }
}

function saveChartPreference(userId: number, range: string, interval: string) {
  if (typeof window === 'undefined') {
    return;
  }
  try {
    window.localStorage.setItem(chartPreferenceStorageKey(userId), JSON.stringify({ range, interval }));
  } catch {
    // Ignore storage failures; the in-memory chart selection still applies.
  }
}

function chartPreferenceStorageKey(userId: number) {
  return `${CHART_PREFERENCE_STORAGE_PREFIX}.${userId}`;
}

function sortThemes(themes: ThemeWatch[]) {
  return [...themes].sort((left, right) => left.name.localeCompare(right.name));
}

function symbolKey(symbol?: string | null) {
  return normalizeSymbol(symbol);
}

function indicatorCodeKey(code?: string | null) {
  return code?.trim().toUpperCase() ?? '';
}

function themeCandidateNote(themeName: string | undefined, candidate: ThemeStockRecommendation | CandidateInsight) {
  const candidateThemeName = 'themeName' in candidate ? candidate.themeName : null;
  return [
    `테마 리서치${themeName || candidateThemeName ? `(${themeName || candidateThemeName})` : ''}에서 발견된 후보입니다.`,
    'catalyst' in candidate ? candidate.catalyst : null,
    candidate.reason,
  ]
    .filter((value) => value && value.trim())
    .join(' ');
}

function applyAssetInsight(
  current: AssetPosition,
  insight: NonNullable<AnalysisResponse['assetInsight']>,
  price?: number | null,
): AssetPosition {
  return {
    ...current,
    hasPosition: insight.hasPosition,
    quantity: insight.quantity ?? current.quantity,
    averagePrice: insight.averagePrice ?? current.averagePrice,
    currentPrice: price ?? current.currentPrice,
    investedAmount: insight.investedAmount ?? current.investedAmount,
    marketValue: insight.marketValue ?? current.marketValue,
    unrealizedProfitAmount: insight.unrealizedProfitAmount ?? current.unrealizedProfitAmount,
    unrealizedProfitPercent: insight.unrealizedProfitPercent ?? current.unrealizedProfitPercent,
    stopLossPrice: insight.stopLossPrice ?? current.stopLossPrice,
    takeProfitPrice: insight.takeProfitPrice ?? current.takeProfitPrice,
    addBuyPrice: insight.addBuyPrice ?? current.addBuyPrice,
    positionStatus: insight.riskLevel,
    managementSignal: insight.actionLabel,
    managementSummary: insight.summary,
    actionItems: insight.actionItems,
  };
}

function DecisionStrip({
  stock,
  analysis,
  indicators,
}: {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  indicators: number;
}) {
  const level = analysis?.recommendationLevel ?? stock?.lastRecommendationLevel ?? 3;
  const action = analysis?.tradePlan?.nowActionLabel ?? actionLabel(analysis?.recommendationAction ?? stock?.lastRecommendationAction ?? 'HOLD');

  return (
    <section className="decision-strip">
      <div className="decision-identity">
        <span className={`level level-${level}`}>{level || '-'}</span>
        <div>
          <p className="eyebrow">Active Target</p>
          <h2>{stockDisplayName(stock)}</h2>
          <span>{stockSecondaryLabel(stock, 'Watchlist')}</span>
        </div>
      </div>
      <div className="decision-metrics">
        <StripMetric label="현재가" value={formatNumber(analysis?.price ?? stock?.lastPrice, stock?.currency)} />
        <StripMetric label="변동률" value={formatPercent(analysis?.changePercent ?? stock?.lastChangePercent)} />
        <StripMetric label="지금 판단" value={action} />
        <StripMetric label="도구" value={`${indicators || 0}개`} />
      </div>
    </section>
  );
}

function StripMetric({ label, value }: { label: string; value: string }) {
  return (
    <div className="strip-metric">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function actionLabel(action?: string | null) {
  switch (action) {
    case 'STRONG_BUY':
      return '강한 매수';
    case 'BUY':
      return '매수';
    case 'SELL':
      return '매도';
    case 'STRONG_SELL':
      return '강한 매도';
    default:
      return '관망';
  }
}

function humanizeErrorMessage(value: string) {
  const source = value.trim();
  if (!source) {
    return '요청 처리 중 오류가 발생했습니다.';
  }

  const parsed = parseHtmlErrorMessage(source);
  const text = decodeHtmlEntities(stripHtml(parsed || source))
    .replace(/\s+/g, ' ')
    .trim();
  return text || '요청 처리 중 오류가 발생했습니다.';
}

function parseHtmlErrorMessage(source: string) {
  if (!/<[a-z][\s\S]*>/i.test(source)) {
    return source;
  }

  if (typeof DOMParser !== 'undefined') {
    const document = new DOMParser().parseFromString(source, 'text/html');
    const heading = document.querySelector('h1, h2, title')?.textContent?.trim();
    if (heading) {
      return heading;
    }
    const body = document.body?.textContent?.trim();
    if (body) {
      return body;
    }
  }

  return (
    matchTagText(source, 'h1') ??
    matchTagText(source, 'h2') ??
    matchTagText(source, 'title') ??
    source
  );
}

function matchTagText(source: string, tagName: string) {
  const pattern = new RegExp(`<${tagName}[^>]*>([\\s\\S]*?)<\\/${tagName}>`, 'i');
  return pattern.exec(source)?.[1]?.trim() ?? null;
}

function stripHtml(value: string) {
  return value
    .replace(/<!--[\s\S]*?-->/g, ' ')
    .replace(/<script[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style[\s\S]*?<\/style>/gi, ' ')
    .replace(/<[^>]+>/g, ' ');
}

function decodeHtmlEntities(value: string) {
  if (typeof document !== 'undefined') {
    const textarea = document.createElement('textarea');
    textarea.innerHTML = value;
    return textarea.value;
  }

  return value
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'");
}

function realtimeStatusLabel(status: RealtimeStatus) {
  switch (status) {
    case 'connected':
      return 'Live';
    case 'connecting':
      return '연결 중';
    case 'error':
      return '연결 오류';
    default:
      return '재연결 대기';
  }
}

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}

function formatNumber(value?: number | null, currency?: string | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const absolute = Math.abs(value);
  const maximumFractionDigits = currency === 'KRW' || absolute >= 1000 ? 0 : absolute >= 100 ? 2 : absolute >= 1 ? 3 : 4;
  const formatted = value.toLocaleString(undefined, { maximumFractionDigits });
  return currency ? `${currency} ${formatted}` : formatted;
}

function formatSignedNumber(value?: number | null, currency?: string | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : value < 0 ? '-' : '';
  return `${sign}${formatNumber(Math.abs(value), currency)}`;
}

function formatQuantity(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return value.toLocaleString(undefined, { maximumFractionDigits: 6 });
}

function formatRange(from?: number | null, to?: number | null) {
  if (from == null && to == null) {
    return '-';
  }
  if (from != null && to != null) {
    return `${formatNumber(from)} ~ ${formatNumber(to)}`;
  }
  return formatNumber(from ?? to);
}
