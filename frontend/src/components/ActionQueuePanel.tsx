import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  DatabaseZap,
  ListPlus,
  RefreshCw,
  Route,
  Target,
} from 'lucide-react';
import { useMemo, useState } from 'react';
import {
  normalizeSymbol,
  symbolDisplayName,
  symbolDisplayText,
  type SymbolDisplayLookup,
} from '../lib/display';
import type {
  AlertActionItem,
  AlertActionItemRequest,
  CandidateInsight,
  MarketDataProviderStatus,
  MarketEvent,
  PortfolioDashboard,
  RebalanceProposal,
  StockTarget,
} from '../types/api';
import { Button } from './ui/button';

interface Props {
  dashboard?: PortfolioDashboard | null;
  stocks: StockTarget[];
  providers: MarketDataProviderStatus[];
  events: MarketEvent[];
  rebalance?: RebalanceProposal | null;
  symbolDisplayLookup?: SymbolDisplayLookup;
  addingSymbol?: string | null;
  onSelectSymbol: (symbol: string) => void;
  onAddCandidate?: (candidate: CandidateInsight) => Promise<void>;
  onRefreshSelectedCalendar?: () => Promise<void>;
  onUpdateActionItem?: (id: number, payload: AlertActionItemRequest) => Promise<void>;
}

type QueueTone = 'danger' | 'warning' | 'positive' | 'neutral';

export interface QueueItem {
  id: string;
  title: string;
  description: string;
  meta: string;
  tone: QueueTone;
  priority: number;
  createdAt?: string | null;
  symbol?: string | null;
  actionLabel?: string;
  candidate?: CandidateInsight;
  actionItem?: AlertActionItem;
  kind: 'alert' | 'rebalance' | 'event' | 'candidate' | 'provider' | 'stale' | 'system';
}

const DEFAULT_VISIBLE_COUNT = 8;

export function ActionQueuePanel({
  dashboard,
  stocks,
  providers,
  events,
  rebalance,
  symbolDisplayLookup,
  addingSymbol,
  onSelectSymbol,
  onAddCandidate,
  onRefreshSelectedCalendar,
  onUpdateActionItem,
}: Props) {
  const [expanded, setExpanded] = useState(false);
  const items = useMemo(
    () => buildActionQueue({ dashboard, stocks, providers, events, rebalance, symbolDisplayLookup }),
    [dashboard, stocks, providers, events, rebalance, symbolDisplayLookup],
  );
  const visibleItems = expanded ? items : items.slice(0, DEFAULT_VISIBLE_COUNT);
  const hasHiddenItems = items.length > visibleItems.length;

  return (
    <section className="panel action-queue-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Today&apos;s Queue</p>
          <h2>오늘의 액션 큐</h2>
        </div>
        <Target size={18} />
      </div>

      <div className="queue-summary-grid">
        <QueueMetric label="긴급" value={items.filter((item) => item.tone === 'danger').length} tone="danger" />
        <QueueMetric label="확인" value={items.filter((item) => item.tone === 'warning').length} tone="warning" />
        <QueueMetric label="기회" value={items.filter((item) => item.tone === 'positive').length} tone="positive" />
        <QueueMetric label="전체" value={items.length} />
      </div>

      {visibleItems.length > 0 ? (
        <div className="action-queue-list">
          {visibleItems.map((item) => {
            const adding = item.candidate && addingSymbol === normalizeSymbol(item.candidate.symbol);
            return (
              <div className={`action-queue-row ${item.tone}`} key={item.id}>
                <div className="action-queue-icon">{queueIcon(item.kind, item.tone)}</div>
                <div className="action-queue-main">
                  <span>{item.meta}</span>
                  <strong>{item.title}</strong>
                  <p>{item.description}</p>
                </div>
                <div className="action-queue-actions">
                  {item.actionItem ? (
                    <>
                      {item.symbol && (
                        <Button type="button" variant="secondary" size="sm" onClick={() => onSelectSymbol(item.symbol!)}>
                          분석
                        </Button>
                      )}
                      <Button
                        type="button"
                        variant="secondary"
                        size="sm"
                        onClick={() => onUpdateActionItem?.(item.actionItem!.id, { status: 'ACKNOWLEDGED' })}
                      >
                        확인
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        onClick={() => onUpdateActionItem?.(item.actionItem!.id, { status: 'DONE' })}
                      >
                        완료
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        onClick={() => onUpdateActionItem?.(item.actionItem!.id, { status: 'IGNORED' })}
                      >
                        무시
                      </Button>
                    </>
                  ) : item.candidate ? (
                    item.candidate.registered ? (
                      <b className="queue-status">
                        <CheckCircle2 size={14} />
                        등록
                      </b>
                    ) : (
                      <Button
                        type="button"
                        variant="secondary"
                        size="sm"
                        disabled={adding}
                        onClick={() => onAddCandidate?.(item.candidate!)}
                      >
                        <ListPlus size={14} />
                        {adding ? '추가 중' : '추가'}
                      </Button>
                    )
                  ) : item.symbol ? (
                    <Button type="button" variant="secondary" size="sm" onClick={() => onSelectSymbol(item.symbol!)}>
                      {item.actionLabel ?? '열기'}
                    </Button>
                  ) : item.kind === 'event' ? (
                    <Button type="button" variant="secondary" size="sm" onClick={onRefreshSelectedCalendar}>
                      <RefreshCw size={14} />
                      갱신
                    </Button>
                  ) : null}
                </div>
              </div>
            );
          })}
        </div>
      ) : (
        <div className="empty-state compact">
          <CheckCircle2 size={22} />
          <p>지금 바로 처리할 액션이 없습니다.</p>
        </div>
      )}

      {hasHiddenItems && (
        <Button type="button" variant="ghost" className="queue-expand-button" onClick={() => setExpanded(true)}>
          {items.length - visibleItems.length}개 더 보기
        </Button>
      )}
    </section>
  );
}

export function buildActionQueue({
  dashboard,
  stocks,
  providers,
  events,
  rebalance,
  symbolDisplayLookup,
}: {
  dashboard?: PortfolioDashboard | null;
  stocks: StockTarget[];
  providers: MarketDataProviderStatus[];
  events: MarketEvent[];
  rebalance?: RebalanceProposal | null;
  symbolDisplayLookup?: SymbolDisplayLookup;
}) {
  const items: QueueItem[] = [];
  const actionItems = dashboard?.actionItems ?? [];

  if (actionItems.length > 0) {
    for (const actionItem of actionItems) {
      const symbolName = actionItem.symbol ? symbolDisplayName(actionItem.symbol, symbolDisplayLookup) : actionItem.themeName || '포트폴리오';
      const message = symbolDisplayText(actionItem.message || '후속 판단을 기록하세요.', symbolDisplayLookup);
      const acknowledged = actionItem.status === 'ACKNOWLEDGED';
      items.push({
        id: `action:${actionItem.id}`,
        title: symbolDisplayText(actionItem.title, symbolDisplayLookup),
        description: message,
        meta: `${symbolName} · ${acknowledged ? '확인됨' : toneLabel(actionItem.severity)}`,
        tone: acknowledged ? 'neutral' : toTone(actionItem.severity),
        priority: (acknowledged ? 65 : 115) + toneRank(actionItem.severity) + scoreRank(actionItem.score),
        createdAt: actionItem.alertCreatedAt ?? actionItem.updatedAt,
        symbol: actionItem.symbol,
        actionLabel: '분석',
        actionItem,
        kind: 'alert',
      });
    }
  } else {
    for (const alert of dashboard?.alerts ?? []) {
      const symbolName = alert.symbol ? symbolDisplayName(alert.symbol, symbolDisplayLookup) : '포트폴리오';
      const message = symbolDisplayText(alert.message, symbolDisplayLookup);
      items.push({
        id: `alert:${alert.id}`,
        title: symbolDisplayText(alert.title, symbolDisplayLookup),
        description: message,
        meta: `${symbolName} · ${toneLabel(alert.severity)}`,
        tone: toTone(alert.severity),
        priority: 100 + toneRank(alert.severity) + scoreRank(alert.score),
        createdAt: alert.createdAt,
        symbol: alert.symbol,
        actionLabel: '분석',
        kind: 'alert',
      });
    }
  }

  for (const item of rebalance?.items ?? []) {
    if (item.action === 'HOLD' && Number(item.tradeAmount ?? 0) === 0) {
      continue;
    }
    const actionTone = item.action === 'SELL' ? 'warning' : item.action === 'BUY' ? 'positive' : 'neutral';
    items.push({
      id: `rebalance:${item.targetId}:${item.action}`,
      title: `${symbolDisplayName(item.symbol, symbolDisplayLookup)} ${rebalanceActionLabel(item.action)}`,
      description: symbolDisplayText(item.reason, symbolDisplayLookup),
      meta: `리밸런싱 · ${formatSignedMoney(item.tradeAmount)}`,
      tone: actionTone,
      priority: 70 + Math.min(Math.abs(Number(item.tradeAmount ?? 0)) / Math.max(Number(rebalance?.portfolioValue ?? 1), 1), 1),
      symbol: item.symbol,
      actionLabel: '시뮬레이션',
      kind: 'rebalance',
    });
  }

  for (const event of events) {
    items.push({
      id: `event:${event.id}`,
      title: symbolDisplayText(event.title, symbolDisplayLookup),
      description: symbolDisplayText(event.source || event.category || '이벤트 확인 필요', symbolDisplayLookup),
      meta: `${symbolDisplayName(event.symbol, symbolDisplayLookup)} · ${formatDate(event.eventAt)}`,
      tone: toTone(event.tone),
      priority: 55 + toneRank(event.tone) + recencyRank(event.eventAt),
      createdAt: event.eventAt,
      symbol: event.symbol,
      actionLabel: '차트',
      kind: 'event',
    });
  }

  for (const candidate of dashboard?.promotionCandidates ?? []) {
    if (candidate.registered) {
      continue;
    }
    items.push({
      id: `candidate:${candidate.symbol}`,
      title: candidate.name || symbolDisplayName(candidate.symbol, symbolDisplayLookup, '종목명 미확인'),
      description: candidate.reason || `${candidate.detections}회 포착된 테마 후보입니다.`,
      meta: `${candidate.themeName || '테마'} · ${candidate.detections}회 포착`,
      tone: 'positive',
      priority: 45 + candidate.detections + scoreRank(candidate.averageThemeRelevanceScore),
      createdAt: candidate.lastSeenAt,
      symbol: candidate.symbol,
      candidate,
      kind: 'candidate',
    });
  }

  for (const provider of providers) {
    if (provider.status.toUpperCase() === 'OK') {
      continue;
    }
    items.push({
      id: `provider:${provider.providerKey}`,
      title: `${provider.providerName} 데이터 확인`,
      description: provider.lastError || `성공 ${provider.successCount} / 실패 ${provider.failureCount}`,
      meta: `시장 데이터 · ${provider.status}`,
      tone: 'danger',
      priority: 120 + provider.failureCount,
      createdAt: provider.lastCheckedAt,
      kind: 'provider',
    });
  }

  for (const stock of stocks) {
    if (!stock.active || stock.lastAnalyzedAt) {
      continue;
    }
    items.push({
      id: `stale:${stock.id}`,
      title: `${symbolDisplayName(stock.symbol, symbolDisplayLookup)} 첫 분석 필요`,
      description: '실시간 분석 대상이지만 아직 분석 기록이 없습니다.',
      meta: `${stock.refreshIntervalSeconds}초 주기 · 분석 대기`,
      tone: 'warning',
      priority: 65,
      symbol: stock.symbol,
      actionLabel: '분석',
      kind: 'stale',
    });
  }

  return items.sort((left, right) => {
    const priority = right.priority - left.priority;
    if (priority !== 0) return priority;
    return toTimestamp(right.createdAt) - toTimestamp(left.createdAt);
  });
}

function QueueMetric({ label, value, tone }: { label: string; value: number; tone?: QueueTone }) {
  return (
    <div className={`queue-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value.toLocaleString()}</strong>
    </div>
  );
}

function queueIcon(kind: QueueItem['kind'], tone: QueueTone) {
  const className = `queue-icon ${tone}`;
  switch (kind) {
    case 'provider':
      return <DatabaseZap className={className} size={16} />;
    case 'rebalance':
      return <Route className={className} size={16} />;
    case 'event':
      return <CalendarClock className={className} size={16} />;
    case 'candidate':
      return <ListPlus className={className} size={16} />;
    case 'stale':
      return <RefreshCw className={className} size={16} />;
    default:
      return <AlertTriangle className={className} size={16} />;
  }
}

function toneLabel(value?: string | null) {
  switch (value) {
    case 'danger':
      return '위험';
    case 'warning':
      return '주의';
    case 'positive':
      return '기회';
    default:
      return '확인';
  }
}

function toTone(value?: string | null): QueueTone {
  switch (value) {
    case 'danger':
      return 'danger';
    case 'warning':
      return 'warning';
    case 'positive':
      return 'positive';
    default:
      return 'neutral';
  }
}

function toneRank(value?: string | null) {
  switch (value) {
    case 'danger':
      return 20;
    case 'warning':
      return 12;
    case 'positive':
      return 8;
    default:
      return 0;
  }
}

function scoreRank(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return 0;
  }
  return Math.abs(value);
}

function recencyRank(value?: string | null) {
  const timestamp = toTimestamp(value);
  if (!timestamp) {
    return 0;
  }
  const hours = Math.abs(Date.now() - timestamp) / 36e5;
  return 1 / Math.max(hours, 1);
}

function toTimestamp(value?: string | null) {
  if (!value) {
    return 0;
  }
  const timestamp = new Date(value).getTime();
  return Number.isNaN(timestamp) ? 0 : timestamp;
}

function rebalanceActionLabel(action?: string | null) {
  switch (action) {
    case 'BUY':
      return '매수 검토';
    case 'SELL':
      return '비중 축소 검토';
    default:
      return '비중 확인';
  }
}

function formatDate(value?: string | null) {
  if (!value) return '일정 미정';
  return new Date(value).toLocaleString(undefined, { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
}

function formatSignedMoney(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : value < 0 ? '-' : '';
  return `${sign}${Math.abs(value).toLocaleString(undefined, { maximumFractionDigits: Math.abs(value) >= 1000 ? 0 : 2 })}`;
}
