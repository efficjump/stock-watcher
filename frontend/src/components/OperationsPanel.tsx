import {
  BellRing,
  CalendarDays,
  DatabaseZap,
  RefreshCw,
  Route,
  Send,
  ShieldAlert,
  Trash2,
} from 'lucide-react';
import { stockDisplayName, symbolDisplayName, symbolDisplayText, type SymbolDisplayLookup } from '../lib/display';
import type {
  MarketDataProviderStatus,
  MarketEvent,
  NotificationDelivery,
  NotificationDispatchResponse,
  RebalanceProposal,
  StockTarget,
} from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  symbolDisplayLookup?: SymbolDisplayLookup;
  providers: MarketDataProviderStatus[];
  deliveries: NotificationDelivery[];
  dispatchResult?: NotificationDispatchResponse | null;
  rebalance?: RebalanceProposal | null;
  events: MarketEvent[];
  busy?: boolean;
  calendarBusy?: boolean;
  onDispatch: (dryRun: boolean) => Promise<void>;
  onRefreshCalendar: (includeAi: boolean) => Promise<void>;
  onDeleteEvent: (eventId: number) => Promise<void>;
}

export function OperationsPanel({
  stock,
  symbolDisplayLookup,
  providers,
  deliveries,
  dispatchResult,
  rebalance,
  events,
  busy = false,
  calendarBusy = false,
  onDispatch,
  onRefreshCalendar,
  onDeleteEvent,
}: Props) {
  return (
    <section className="panel operations-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Operations Loop</p>
          <h2>알림·데이터·리밸런싱</h2>
        </div>
        <Route size={18} />
      </div>

      <div className="ops-grid">
        <div className="ops-section">
          <div className="ops-title">
            <BellRing size={16} />
            <strong>외부 알림</strong>
          </div>
          <div className="ops-actions">
            <Button type="button" variant="secondary" size="sm" disabled={busy} onClick={() => onDispatch(true)}>
              <ShieldAlert size={14} />
              리허설
            </Button>
            <Button type="button" size="sm" disabled={busy} onClick={() => onDispatch(false)}>
              {busy ? <RefreshCw className="spin" size={14} /> : <Send size={14} />}
              발송
            </Button>
          </div>
          {dispatchResult && (
            <p className="ops-summary">
              대상 {dispatchResult.considered}개 · 발송 {dispatchResult.delivered} · 보류 {dispatchResult.skipped} · 실패 {dispatchResult.failed}
            </p>
          )}
          <div className="ops-list compact-list">
            {deliveries.slice(0, 4).map((delivery) => (
              <div key={`${delivery.id}-${delivery.alertId}-${delivery.createdAt}`} className={`ops-row ${delivery.status.toLowerCase()}`}>
                <span>{delivery.channelName} · {delivery.status}</span>
                <strong>{delivery.symbol ? `${symbolDisplayName(delivery.symbol, symbolDisplayLookup)} · ` : ''}{symbolDisplayText(delivery.title, symbolDisplayLookup)}</strong>
              </div>
            ))}
            {deliveries.length === 0 && <p className="muted-note">아직 발송 기록이 없습니다.</p>}
          </div>
        </div>

        <div className="ops-section">
          <div className="ops-title">
            <DatabaseZap size={16} />
            <strong>시장 데이터</strong>
          </div>
          <div className="ops-list">
            {providers.map((provider) => (
              <div key={provider.providerKey} className={`provider-row ${provider.status.toLowerCase()}`}>
                <div>
                  <strong>{provider.providerName}</strong>
                  <span>{provider.status} · 성공 {provider.successCount} / 실패 {provider.failureCount}</span>
                </div>
                <b>{provider.lastLatencyMs == null ? '-' : `${provider.lastLatencyMs}ms`}</b>
              </div>
            ))}
            {providers.length === 0 && <p className="muted-note">provider 상태 기록이 아직 없습니다.</p>}
          </div>
        </div>

        <div className="ops-section">
          <div className="ops-title">
            <CalendarDays size={16} />
            <strong>이벤트 캘린더</strong>
          </div>
          <div className="ops-actions">
            <Button type="button" variant="secondary" size="sm" disabled={!stock || calendarBusy} onClick={() => onRefreshCalendar(true)}>
              <RefreshCw className={calendarBusy ? 'spin' : undefined} size={14} />
              {stock ? `${stockDisplayName(stock)} 갱신` : '종목 선택'}
            </Button>
          </div>
          <div className="ops-list">
            {events.slice(0, 6).map((event) => (
              <div key={event.id} className={`event-row ${event.tone}`}>
                <div>
                  <span>{symbolDisplayName(event.symbol, symbolDisplayLookup)} · {event.category} · {formatDate(event.eventAt)}</span>
                  <strong>{symbolDisplayText(event.title, symbolDisplayLookup)}</strong>
                  {event.source && <small>{symbolDisplayText(event.source, symbolDisplayLookup)}</small>}
                </div>
                <button type="button" aria-label="이벤트 삭제" onClick={() => onDeleteEvent(event.id)}>
                  <Trash2 size={14} />
                </button>
              </div>
            ))}
            {events.length === 0 && <p className="muted-note">다가오는 이벤트가 아직 없습니다.</p>}
          </div>
        </div>

        <div className="ops-section">
          <div className="ops-title">
            <Route size={16} />
            <strong>리밸런싱</strong>
          </div>
          {rebalance ? (
            <>
              <p className="ops-summary">
                포트폴리오 {formatMoney(rebalance.portfolioValue)} · 현금 {formatMoney(rebalance.availableCash)} · 이탈 {formatPercentValue(rebalance.totalDriftPercent)}
              </p>
              <div className="ops-list">
                {rebalance.items.slice(0, 6).map((item) => (
                  <div key={item.targetId} className={`rebalance-row ${item.action.toLowerCase()}`}>
                    <div>
                      <span>{symbolDisplayName(item.symbol, symbolDisplayLookup)} · {item.action}</span>
                      <strong>{formatSignedMoney(item.tradeAmount)}</strong>
                    </div>
                    <small>{symbolDisplayText(item.reason, symbolDisplayLookup)}</small>
                  </div>
                ))}
                {rebalance.items.length === 0 && <p className="muted-note">보유 자산 입력 후 계산됩니다.</p>}
              </div>
            </>
          ) : (
            <p className="muted-note">리밸런싱 제안을 불러오는 중입니다.</p>
          )}
        </div>
      </div>
    </section>
  );
}

function formatDate(value?: string | null) {
  if (!value) return '-';
  return new Date(value).toLocaleString(undefined, { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
}

function formatMoney(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: Math.abs(value) >= 1000 ? 0 : 2 });
}

function formatSignedMoney(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : value < 0 ? '-' : '';
  return `${sign}${formatMoney(Math.abs(value))}`;
}

function formatPercentValue(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${value.toLocaleString(undefined, { maximumFractionDigits: 1 })}%`;
}
