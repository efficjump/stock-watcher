export interface AuthUser {
  id: number;
  username: string;
  displayName: string;
}

export interface AuthRequest {
  username: string;
  password: string;
  displayName?: string;
}

export interface StockTarget {
  id: number;
  symbol: string;
  name?: string | null;
  exchangeName?: string | null;
  currency?: string | null;
  active: boolean;
  refreshIntervalSeconds: number;
  chartRange: string;
  chartInterval: string;
  note?: string | null;
  lastPrice?: number | null;
  lastChangePercent?: number | null;
  lastRecommendationLevel?: number | null;
  lastRecommendationAction?: string | null;
  lastAnalyzedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface StockTargetRequest {
  symbol: string;
  name?: string;
  exchangeName?: string;
  currency?: string;
  active?: boolean;
  refreshIntervalSeconds?: number;
  chartRange?: string;
  chartInterval?: string;
  note?: string;
}

export interface IndicatorDefinition {
  id: number;
  code: string;
  name: string;
  category: string;
  description: string;
  defaultParamsJson: string;
  enabled: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface IndicatorSetting {
  id: number;
  indicatorDefinitionId: number;
  code: string;
  name: string;
  category: string;
  description: string;
  enabled: boolean;
  weight: number;
  paramsJson: string;
  defaultParamsJson: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface Candle {
  time: string;
  open?: number | null;
  high?: number | null;
  low?: number | null;
  close: number;
  volume?: number | null;
}

export interface IndicatorSignal {
  code: string;
  name: string;
  recommendation: string;
  value?: number | null;
  score: number;
  confidence: number;
  explanation: string;
}

export interface TradePlan {
  nowAction: string;
  nowActionLabel: string;
  marketBias: string;
  buyTiming: string;
  sellTiming: string;
  entryFrom?: number | null;
  entryTo?: number | null;
  stopLoss?: number | null;
  takeProfit1?: number | null;
  takeProfit2?: number | null;
  trailingStop?: number | null;
  riskReward?: number | null;
  invalidation: string;
  riskNote: string;
  reasons: string[];
}

export interface AssetPositionInsight {
  hasPosition: boolean;
  quantity?: number | null;
  averagePrice?: number | null;
  investedAmount?: number | null;
  marketValue?: number | null;
  unrealizedProfitAmount?: number | null;
  unrealizedProfitPercent?: number | null;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  addBuyPrice?: number | null;
  actionLabel: string;
  riskLevel: string;
  summary: string;
  actionItems: string[];
}

export interface AssetPosition {
  id?: number | null;
  targetId: number;
  symbol: string;
  name?: string | null;
  currency?: string | null;
  hasPosition: boolean;
  active: boolean;
  quantity: number;
  averagePrice: number;
  currentPrice?: number | null;
  investedAmount: number;
  marketValue: number;
  unrealizedProfitAmount: number;
  unrealizedProfitPercent?: number | null;
  stopLossPrice?: number | null;
  stopLossGapPercent?: number | null;
  takeProfitPrice?: number | null;
  takeProfitGapPercent?: number | null;
  addBuyPrice?: number | null;
  addBuyGapPercent?: number | null;
  maxAdditionalBuyAmount?: number | null;
  targetWeightPercent?: number | null;
  riskBudgetPercent?: number | null;
  trailingStopPercent?: number | null;
  positionStatus: string;
  managementSignal: string;
  managementSummary: string;
  actionItems: string[];
  note?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface AssetPositionRequest {
  quantity: number;
  averagePrice: number;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  addBuyPrice?: number | null;
  maxAdditionalBuyAmount?: number | null;
  targetWeightPercent?: number | null;
  riskBudgetPercent?: number | null;
  trailingStopPercent?: number | null;
  active?: boolean;
  note?: string | null;
}

export interface AnalysisResponse {
  targetId: number;
  symbol: string;
  price?: number | null;
  changePercent?: number | null;
  recommendationLevel: number;
  recommendationAction: string;
  signalScore: number;
  confidence: number;
  summary: string;
  tradePlan?: TradePlan | null;
  assetInsight?: AssetPositionInsight | null;
  aiInsight?: string | null;
  chartRange?: string | null;
  chartInterval?: string | null;
  analyzedAt?: string | null;
  indicators: IndicatorSignal[];
}

export interface SignalTimelineItem {
  id: string;
  targetId: number;
  symbol: string;
  severity: 'positive' | 'warning' | 'danger' | 'neutral' | string;
  direction: 'BUY' | 'SELL' | 'WATCH' | string;
  action: string;
  actionLabel: string;
  title: string;
  message: string;
  chartRange?: string | null;
  chartInterval?: string | null;
  price?: number | null;
  changePercent?: number | null;
  score?: number | null;
  confidence?: number | null;
  recommendationLevel?: number | null;
  createdAt?: string | null;
}

export interface IndicatorMetric {
  code: string;
  name: string;
  trainAccuracy?: number | null;
  testAccuracy?: number | null;
  trainSignals: number;
  testSignals: number;
  averageScore?: number | null;
  stabilityScore?: number | null;
  effectivenessScore?: number | null;
  verdict?: string | null;
}

export interface BacktestResponse {
  id: number;
  targetId: number;
  symbol: string;
  trainStart: string;
  trainEnd: string;
  testStart: string;
  testEnd: string;
  startingCapital: number;
  finalCapital: number;
  profitAmount: number;
  returnPercent: number;
  benchmarkSymbol?: string | null;
  benchmarkReturnPercent?: number | null;
  excessReturnPercent?: number | null;
  maxDrawdownPercent?: number | null;
  sharpeRatio?: number | null;
  tradeCostAmount?: number | null;
  walkForwardScore?: number | null;
  winRate: number;
  trades: number;
  bestIndicatorCode?: string | null;
  bestIndicatorName?: string | null;
  bestIndicatorAccuracy?: number | null;
  bestIndicatorEffectiveness?: number | null;
  resultSummary?: string | null;
  aiRecommendation?: string | null;
  createdAt: string;
  metrics: IndicatorMetric[];
  walkForwardWindows: BacktestWalkForwardWindow[];
}

export interface BacktestWalkForwardWindow {
  start: string;
  end: string;
  returnPercent?: number | null;
  benchmarkReturnPercent?: number | null;
  excessReturnPercent?: number | null;
  maxDrawdownPercent?: number | null;
  trades: number;
}

export interface SystemSetting {
  key: string;
  value: string;
  description?: string | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface ThemeWatch {
  id: number;
  name: string;
  query: string;
  enabled: boolean;
  refreshIntervalSeconds: number;
  maxRecommendations: number;
  lastSummary?: string | null;
  lastSentimentScore?: number | null;
  lastOpportunityScore?: number | null;
  lastRecommendationCount?: number | null;
  lastCollectedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface ThemeWatchRequest {
  name: string;
  query?: string;
  enabled?: boolean;
  refreshIntervalSeconds?: number;
  maxRecommendations?: number;
}

export interface ThemeNewsItem {
  title: string;
  source?: string | null;
  url?: string | null;
  publishedAt?: string | null;
  snippet?: string | null;
  matchedSymbol?: string | null;
  themeName?: string | null;
  impactLabel?: string | null;
  impactScore?: number | null;
  impactReason?: string | null;
  affectedSymbols: string[];
  sourceTrustScore?: number | null;
  sourceTrustLabel?: string | null;
  clusterKey?: string | null;
  clusterSize?: number | null;
  duplicate?: boolean | null;
}

export interface ThemeStockRecommendation {
  symbol: string;
  name?: string | null;
  registered: boolean;
  price?: number | null;
  changePercent?: number | null;
  recommendationLevel?: number | null;
  recommendationAction?: string | null;
  signalScore?: number | null;
  confidence?: number | null;
  themeRelevanceScore?: number | null;
  catalyst?: string | null;
  reason?: string | null;
  topSignals: string[];
}

export interface ThemeResearchRun {
  id: number;
  themeId: number;
  themeName: string;
  query: string;
  summary?: string | null;
  sentimentScore?: number | null;
  opportunityScore?: number | null;
  keyDrivers: string[];
  risks: string[];
  articles: ThemeNewsItem[];
  recommendations: ThemeStockRecommendation[];
  createdAt: string;
}

export interface InvestmentMemo {
  id: number;
  targetId: number;
  symbol: string;
  title: string;
  body?: string | null;
  status: string;
  dueAt?: string | null;
  sourceUrl?: string | null;
  linkedThemeName?: string | null;
  decisionAction?: string | null;
  plannedPrice?: number | null;
  plannedQuantity?: number | null;
  actualPrice?: number | null;
  outcomePercent?: number | null;
  reviewSummary?: string | null;
  reviewedAt?: string | null;
  createdAt: string;
  updatedAt?: string | null;
}

export interface InvestmentMemoRequest {
  title: string;
  body?: string | null;
  status?: string | null;
  dueAt?: string | null;
  sourceUrl?: string | null;
  linkedThemeName?: string | null;
  decisionAction?: string | null;
  plannedPrice?: number | null;
  plannedQuantity?: number | null;
}

export interface ChartEvent {
  id: string;
  type: string;
  tone: 'positive' | 'danger' | 'neutral' | string;
  label: string;
  title: string;
  description?: string | null;
  url?: string | null;
  themeName?: string | null;
  source?: string | null;
  score?: number | null;
  time: string;
}

export interface AlertSignal {
  id: string;
  severity: 'positive' | 'warning' | 'danger' | 'neutral' | string;
  title: string;
  message: string;
  symbol?: string | null;
  themeName?: string | null;
  score?: number | null;
  createdAt?: string | null;
}

export interface CandidateInsight {
  symbol: string;
  name?: string | null;
  themeName?: string | null;
  registered: boolean;
  detections: number;
  averageThemeRelevanceScore?: number | null;
  bestSignalScore?: number | null;
  bestRecommendationLevel?: number | null;
  recommendationAction?: string | null;
  reason?: string | null;
  firstSeenAt?: string | null;
  lastSeenAt?: string | null;
}

export interface ThemePerformance {
  themeId: number;
  themeName: string;
  runCount: number;
  candidateCount: number;
  averageSentimentScore?: number | null;
  averageOpportunityScore?: number | null;
  buySignalRate?: number | null;
  topSymbol?: string | null;
  topReturnPercent?: number | null;
}

export interface PortfolioExposure {
  name: string;
  type: string;
  value?: number | null;
  percent?: number | null;
  count?: number | null;
}

export interface PortfolioDashboard {
  investedAmount?: number | null;
  marketValue?: number | null;
  unrealizedProfitAmount?: number | null;
  unrealizedProfitPercent?: number | null;
  riskScore?: number | null;
  exposures: PortfolioExposure[];
  alerts: AlertSignal[];
  actionItems: AlertActionItem[];
  promotionCandidates: CandidateInsight[];
  themePerformance: ThemePerformance[];
}

export interface AlertActionItem {
  id: number;
  alertKey: string;
  severity: 'positive' | 'warning' | 'danger' | 'neutral' | string;
  symbol?: string | null;
  themeName?: string | null;
  title: string;
  message?: string | null;
  score?: number | null;
  status: 'OPEN' | 'ACKNOWLEDGED' | 'DONE' | 'IGNORED' | string;
  actionNote?: string | null;
  linkedMemoId?: number | null;
  alertCreatedAt?: string | null;
  completedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface AlertActionItemRequest {
  status?: string | null;
  actionNote?: string | null;
  linkedMemoId?: number | null;
}

export interface NotificationDelivery {
  id?: number | null;
  alertId: string;
  channelName: string;
  channelType: string;
  severity: string;
  status: string;
  symbol?: string | null;
  title?: string | null;
  message?: string | null;
  createdAt?: string | null;
}

export interface NotificationDispatchResponse {
  considered: number;
  delivered: number;
  skipped: number;
  failed: number;
  deliveries: NotificationDelivery[];
}

export interface MarketDataProviderStatus {
  providerKey: string;
  providerName: string;
  providerUrl: string;
  status: string;
  successCount: number;
  failureCount: number;
  lastLatencyMs?: number | null;
  lastCheckedAt?: string | null;
  lastError?: string | null;
}

export interface MarketEvent {
  id: number;
  targetId?: number | null;
  symbol: string;
  title: string;
  category: string;
  tone: 'positive' | 'warning' | 'danger' | 'neutral' | string;
  impactScore?: number | null;
  eventAt?: string | null;
  sourceUrl?: string | null;
  source?: string | null;
  generatedBy: string;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface MarketEventRequest {
  targetId?: number | null;
  symbol?: string | null;
  title: string;
  category?: string | null;
  tone?: string | null;
  impactScore?: number | null;
  eventAt?: string | null;
  sourceUrl?: string | null;
  source?: string | null;
}

export interface RebalanceItem {
  targetId: number;
  symbol: string;
  currentValue?: number | null;
  currentWeightPercent?: number | null;
  targetWeightPercent?: number | null;
  targetValue?: number | null;
  tradeAmount?: number | null;
  action: 'BUY' | 'SELL' | 'HOLD' | string;
  reason: string;
}

export interface RebalanceProposal {
  portfolioValue?: number | null;
  availableCash?: number | null;
  totalDriftPercent?: number | null;
  items: RebalanceItem[];
  notes: string[];
  createdAt: string;
}

export interface StrategyTuningItem {
  indicatorCode: string;
  indicatorName: string;
  action: string;
  currentEnabled: boolean;
  suggestedEnabled: boolean;
  currentWeight: number;
  suggestedWeight: number;
  effectivenessScore?: number | null;
  reason: string;
}

export interface StrategyTuningRun {
  id: number;
  targetId: number;
  symbol: string;
  summary?: string | null;
  applied: boolean;
  appliedAt?: string | null;
  createdAt: string;
  aiInsight?: string | null;
  recommendations: StrategyTuningItem[];
}

export interface TradeExecution {
  id: number;
  targetId: number;
  symbol: string;
  action: 'BUY' | 'SELL' | string;
  quantity: number;
  price: number;
  feeAmount?: number | null;
  slippageAmount?: number | null;
  grossAmount?: number | null;
  netAmount?: number | null;
  realizedProfitAmount?: number | null;
  realizedProfitPercent?: number | null;
  sourceType?: string | null;
  sourceRef?: string | null;
  note?: string | null;
  executedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface TradeExecutionRequest {
  action: 'BUY' | 'SELL' | string;
  quantity: number;
  price: number;
  feeAmount?: number | null;
  slippageAmount?: number | null;
  sourceType?: string | null;
  sourceRef?: string | null;
  note?: string | null;
  executedAt?: string | null;
}
