import type {
  AnalysisResponse,
  AuthRequest,
  AuthUser,
  AssetPosition,
  AssetPositionRequest,
  BacktestResponse,
  Candle,
  AlertSignal,
  AlertActionItem,
  AlertActionItemRequest,
  CandidateInsight,
  ChartEvent,
  IndicatorDefinition,
  IndicatorSetting,
  InvestmentMemo,
  InvestmentMemoRequest,
  MarketDataProviderStatus,
  MarketEvent,
  MarketEventRequest,
  NotificationDelivery,
  NotificationDispatchResponse,
  PortfolioDashboard,
  RebalanceProposal,
  SignalTimelineItem,
  StockTarget,
  StockTargetRequest,
  StrategyTuningRun,
  SystemSetting,
  ThemePerformance,
  ThemeResearchRun,
  ThemeNewsItem,
  ThemeWatch,
  ThemeWatchRequest,
  TradeExecution,
  TradeExecutionRequest,
} from '../types/api';

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '/api';

export class ApiError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers ?? {}),
    },
    ...options,
  });

  const text = response.status === 204 ? '' : await response.text();

  if (!response.ok) {
    let message = response.statusText;
    try {
      const body = text ? JSON.parse(text) : null;
      message = body.message ?? message;
    } catch {
      message = text || message;
    }
    throw new ApiError(message, response.status);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (text ? JSON.parse(text) : undefined) as T;
}

export const api = {
  me: () => request<AuthUser>('/auth/me'),
  login: (payload: AuthRequest) =>
    request<AuthUser>('/auth/login', { method: 'POST', body: JSON.stringify(payload) }),
  register: (payload: AuthRequest) =>
    request<AuthUser>('/auth/register', { method: 'POST', body: JSON.stringify(payload) }),
  logout: () => request<void>('/auth/logout', { method: 'POST' }),
  stocks: () => request<StockTarget[]>('/stocks'),
  createStock: (payload: StockTargetRequest) =>
    request<StockTarget>('/stocks', { method: 'POST', body: JSON.stringify(payload) }),
  updateStock: (id: number, payload: StockTargetRequest) =>
    request<StockTarget>(`/stocks/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteStock: (id: number) => request<void>(`/stocks/${id}`, { method: 'DELETE' }),
  candles: (id: number, range?: string, interval?: string) => {
    const params = new URLSearchParams();
    if (range) params.set('range', range);
    if (interval) params.set('interval', interval);
    return request<Candle[]>(`/stocks/${id}/candles?${params.toString()}`);
  },
  analyze: (id: number, includeAi: boolean, range?: string, interval?: string) => {
    const params = new URLSearchParams({ includeAi: String(includeAi) });
    if (range) params.set('range', range);
    if (interval) params.set('interval', interval);
    return request<AnalysisResponse>(`/stocks/${id}/analysis?${params.toString()}`);
  },
  analysisHistory: (id: number) => request<AnalysisResponse[]>(`/stocks/${id}/analysis/history`),
  stockThemeNews: (id: number) => request<ThemeNewsItem[]>(`/stocks/${id}/theme-news`),
  stockEvents: (id: number) => request<ChartEvent[]>(`/insights/stocks/${id}/events`),
  stockSignals: (id: number) => request<SignalTimelineItem[]>(`/insights/stocks/${id}/signals`),
  stockMemos: (id: number) => request<InvestmentMemo[]>(`/stocks/${id}/memos`),
  createMemo: (id: number, payload: InvestmentMemoRequest) =>
    request<InvestmentMemo>(`/stocks/${id}/memos`, { method: 'POST', body: JSON.stringify(payload) }),
  updateMemo: (id: number, memoId: number, payload: InvestmentMemoRequest) =>
    request<InvestmentMemo>(`/stocks/${id}/memos/${memoId}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteMemo: (id: number, memoId: number) => request<void>(`/stocks/${id}/memos/${memoId}`, { method: 'DELETE' }),
  reviewMemo: (id: number, memoId: number, includeAi: boolean) =>
    request<InvestmentMemo>(`/stocks/${id}/memos/${memoId}/review?includeAi=${includeAi}`, { method: 'POST' }),
  portfolioDashboard: () => request<PortfolioDashboard>('/insights/portfolio'),
  alerts: () => request<AlertSignal[]>('/insights/alerts'),
  actionItems: () => request<AlertActionItem[]>('/insights/action-items'),
  updateActionItem: (id: number, payload: AlertActionItemRequest) =>
    request<AlertActionItem>(`/insights/action-items/${id}`, { method: 'POST', body: JSON.stringify(payload) }),
  dispatchNotifications: (dryRun = false) =>
    request<NotificationDispatchResponse>('/insights/notifications/dispatch', {
      method: 'POST',
      body: JSON.stringify({ dryRun }),
    }),
  notificationHistory: () => request<NotificationDelivery[]>('/insights/notifications/history'),
  promotionCandidates: () => request<CandidateInsight[]>('/insights/candidates'),
  themePerformance: () => request<ThemePerformance[]>('/insights/themes/performance'),
  marketDataProviders: () => request<MarketDataProviderStatus[]>('/insights/market-data/providers'),
  marketEvents: () => request<MarketEvent[]>('/insights/events'),
  createMarketEvent: (payload: MarketEventRequest) =>
    request<MarketEvent>('/insights/events', { method: 'POST', body: JSON.stringify(payload) }),
  deleteMarketEvent: (eventId: number) => request<void>(`/insights/events/${eventId}`, { method: 'DELETE' }),
  stockCalendar: (id: number) => request<MarketEvent[]>(`/insights/stocks/${id}/calendar`),
  refreshStockCalendar: (id: number, includeAi: boolean) =>
    request<MarketEvent[]>(`/insights/stocks/${id}/calendar/refresh?includeAi=${includeAi}`, { method: 'POST' }),
  rebalance: () => request<RebalanceProposal>('/insights/rebalance'),
  assetPositions: () => request<AssetPosition[]>('/stocks/positions'),
  assetPosition: (id: number) => request<AssetPosition>(`/stocks/${id}/position`),
  saveAssetPosition: (id: number, payload: AssetPositionRequest) =>
    request<AssetPosition>(`/stocks/${id}/position`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteAssetPosition: (id: number) => request<void>(`/stocks/${id}/position`, { method: 'DELETE' }),
  tradeExecutions: (id: number) => request<TradeExecution[]>(`/stocks/${id}/trades`),
  createTradeExecution: (id: number, payload: TradeExecutionRequest) =>
    request<TradeExecution>(`/stocks/${id}/trades`, { method: 'POST', body: JSON.stringify(payload) }),
  updateTradeExecution: (id: number, tradeId: number, payload: TradeExecutionRequest) =>
    request<TradeExecution>(`/stocks/${id}/trades/${tradeId}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteTradeExecution: (id: number, tradeId: number) => request<void>(`/stocks/${id}/trades/${tradeId}`, { method: 'DELETE' }),
  indicators: () => request<IndicatorDefinition[]>('/indicators'),
  indicatorSettings: (id: number) => request<IndicatorSetting[]>(`/stocks/${id}/settings`),
  saveIndicatorSetting: (
    id: number,
    payload: { indicatorDefinitionId: number; enabled: boolean; weight: number; paramsJson: string },
  ) => request<IndicatorSetting>(`/stocks/${id}/settings`, { method: 'POST', body: JSON.stringify(payload) }),
  runBacktest: (
    id: number,
    payload: {
      trainStart: string;
      trainEnd: string;
      testStart: string;
      testEnd: string;
      startingCapital: number;
      feeRatePercent?: number | null;
      slippageRatePercent?: number | null;
      benchmarkSymbol?: string | null;
      includeAi: boolean;
    },
  ) => request<BacktestResponse>(`/stocks/${id}/backtests`, { method: 'POST', body: JSON.stringify(payload) }),
  backtests: (id: number) => request<BacktestResponse[]>(`/stocks/${id}/backtests`),
  suggestStrategyTuning: (id: number, includeAi: boolean) =>
    request<StrategyTuningRun>(`/stocks/${id}/strategy-tuning?includeAi=${includeAi}`, { method: 'POST' }),
  strategyTuningHistory: (id: number) => request<StrategyTuningRun[]>(`/stocks/${id}/strategy-tuning`),
  applyStrategyTuning: (id: number, runId: number) =>
    request<StrategyTuningRun>(`/stocks/${id}/strategy-tuning/${runId}/apply`, { method: 'POST' }),
  settings: () => request<SystemSetting[]>('/settings'),
  saveSetting: (key: string, value: string, description?: string | null) =>
    request<SystemSetting>(`/settings/${encodeURIComponent(key)}`, {
      method: 'PUT',
      body: JSON.stringify({ value, description }),
    }),
  themes: () => request<ThemeWatch[]>('/themes'),
  createTheme: (payload: ThemeWatchRequest) =>
    request<ThemeWatch>('/themes', { method: 'POST', body: JSON.stringify(payload) }),
  updateTheme: (id: number, payload: ThemeWatchRequest) =>
    request<ThemeWatch>(`/themes/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteTheme: (id: number) => request<void>(`/themes/${id}`, { method: 'DELETE' }),
  analyzeTheme: (id: number, includeAi: boolean) =>
    request<ThemeResearchRun>(`/themes/${id}/analysis?includeAi=${includeAi}`, { method: 'POST' }),
  themeHistory: (id: number) => request<ThemeResearchRun[]>(`/themes/${id}/analysis/history`),
};
