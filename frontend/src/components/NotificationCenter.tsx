import {
  AlertTriangle,
  Bell,
  CalendarClock,
  CheckCircle2,
  DatabaseZap,
  ListPlus,
  RefreshCw,
  Route,
  Trash2,
  X,
} from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { normalizeSymbol, type SymbolDisplayLookup } from '../lib/display';
import type {
  AlertActionItemRequest,
  CandidateInsight,
  MarketDataProviderStatus,
  MarketEvent,
  PortfolioDashboard,
  RebalanceProposal,
  StockTarget,
} from '../types/api';
import { buildActionQueue, type QueueItem } from './ActionQueuePanel';
import { Button } from './ui/button';

interface Props {
  storageScope?: string;
  dashboard?: PortfolioDashboard | null;
  stocks: StockTarget[];
  providers: MarketDataProviderStatus[];
  events: MarketEvent[];
  rebalance?: RebalanceProposal | null;
  symbolDisplayLookup?: SymbolDisplayLookup;
  addingSymbol?: string | null;
  systemError?: string | null;
  onSelectSymbol: (symbol: string) => void;
  onAddCandidate?: (candidate: CandidateInsight) => Promise<void>;
  onRefreshSelectedCalendar?: () => Promise<void>;
  onDismissSystemError?: () => void;
  onUpdateActionItem?: (id: number, payload: AlertActionItemRequest) => Promise<void>;
  onNotificationAvailable?: (count: number) => void;
}

const DISMISS_ANIMATION_MS = 180;

export function NotificationCenter({
  storageScope = 'default',
  dashboard,
  stocks,
  providers,
  events,
  rebalance,
  symbolDisplayLookup,
  addingSymbol,
  systemError,
  onSelectSymbol,
  onAddCandidate,
  onRefreshSelectedCalendar,
  onDismissSystemError,
  onUpdateActionItem,
  onNotificationAvailable,
}: Props) {
  const [open, setOpen] = useState(false);
  const [renderPopover, setRenderPopover] = useState(false);
  const [closing, setClosing] = useState(false);
  const [dismissedKeys, setDismissedKeys] = useState<Set<string>>(() => readDismissedKeys(notificationStorageKey(storageScope)));
  const [exitingKeys, setExitingKeys] = useState<Set<string>>(() => new Set());
  const rootRef = useRef<HTMLDivElement | null>(null);
  const dismissTimers = useRef<number[]>([]);
  const notifiedSystemErrorRef = useRef<string | null>(null);
  const storageKey = useMemo(() => notificationStorageKey(storageScope), [storageScope]);
  const items = useMemo(
    () => buildActionQueue({ dashboard, stocks, providers, events, rebalance, symbolDisplayLookup }),
    [dashboard, stocks, providers, events, rebalance, symbolDisplayLookup],
  );
  const systemItem = useMemo<QueueItem | null>(
    () =>
      systemError
        ? {
            id: `system:error:${notificationErrorFingerprint(systemError)}`,
            title: '시스템 오류',
            description: systemError,
            meta: '요청 실패 · 확인 필요',
            tone: 'danger',
            priority: 1000,
            createdAt: new Date().toISOString(),
            kind: 'system',
          }
        : null,
    [systemError],
  );
  const allItems = useMemo(
    () => (systemItem ? [systemItem, ...items] : items),
    [items, systemItem],
  );
  const visibleItems = useMemo(
    () => allItems.filter((item) => !dismissedKeys.has(notificationDismissKey(item))),
    [allItems, dismissedKeys],
  );
  const urgentCount = visibleItems.filter((item) => item.tone === 'danger').length;

  useEffect(() => {
    setDismissedKeys(readDismissedKeys(storageKey));
  }, [storageKey]);

  useEffect(() => {
    writeDismissedKeys(storageKey, dismissedKeys);
  }, [dismissedKeys, storageKey]);

  useEffect(() => {
    if (!systemError) {
      notifiedSystemErrorRef.current = null;
      return;
    }
    const fingerprint = notificationErrorFingerprint(systemError);
    if (notifiedSystemErrorRef.current === fingerprint) {
      return;
    }
    notifiedSystemErrorRef.current = fingerprint;
    onNotificationAvailable?.(visibleItems.length);
  }, [onNotificationAvailable, systemError, visibleItems.length]);

  useEffect(() => {
    if (open) {
      setRenderPopover(true);
      setClosing(false);
      return undefined;
    }
    if (!renderPopover) {
      return undefined;
    }
    setClosing(true);
    const timer = window.setTimeout(() => {
      setRenderPopover(false);
      setClosing(false);
    }, DISMISS_ANIMATION_MS);
    return () => window.clearTimeout(timer);
  }, [open, renderPopover]);

  useEffect(() => {
    return () => {
      dismissTimers.current.forEach((timer) => window.clearTimeout(timer));
    };
  }, []);

  useEffect(() => {
    if (!open) {
      return undefined;
    }

    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    const closeOnOutsideClick = (event: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };

    window.addEventListener('keydown', closeOnEscape);
    window.addEventListener('mousedown', closeOnOutsideClick);
    return () => {
      window.removeEventListener('keydown', closeOnEscape);
      window.removeEventListener('mousedown', closeOnOutsideClick);
    };
  }, [open]);

  const finalizeDismiss = (item: QueueItem) => {
    const key = notificationDismissKey(item);
    if (item.kind === 'system') {
      onDismissSystemError?.();
    }
    setDismissedKeys((current) => cappedDismissedKeys(new Set(current).add(key)));
    setExitingKeys((current) => {
      const next = new Set(current);
      next.delete(key);
      return next;
    });
  };

  const dismiss = (item: QueueItem) => {
    const key = notificationDismissKey(item);
    setExitingKeys((current) => new Set(current).add(key));
    const timer = window.setTimeout(() => finalizeDismiss(item), DISMISS_ANIMATION_MS);
    dismissTimers.current.push(timer);
  };

  const clearVisible = () => {
    const keys = visibleItems.map(notificationDismissKey);
    setExitingKeys((current) => new Set([...current, ...keys]));
    const timer = window.setTimeout(() => {
      if (visibleItems.some((item) => item.kind === 'system')) {
        onDismissSystemError?.();
      }
      setDismissedKeys((current) => cappedDismissedKeys(new Set([...current, ...keys])));
      setExitingKeys((current) => {
        const next = new Set(current);
        keys.forEach((key) => next.delete(key));
        return next;
      });
    }, DISMISS_ANIMATION_MS);
    dismissTimers.current.push(timer);
  };

  return (
    <div className="notification-center" ref={rootRef}>
      <Button
        type="button"
        variant="secondary"
        size="icon"
        className={`notification-trigger ${visibleItems.length > 0 ? 'has-items' : ''}`}
        aria-label={`알림 ${visibleItems.length}개`}
        aria-expanded={open}
        onClick={() => setOpen((current) => !current)}
      >
        <Bell size={16} />
        {visibleItems.length > 0 && <span className={urgentCount > 0 ? 'danger' : ''}>{visibleItems.length}</span>}
      </Button>

      {renderPopover && (
        <div className={`notification-popover ${closing ? 'is-closing' : ''}`} role="dialog" aria-label="알림">
          <div className="notification-head">
            <div>
              <p className="eyebrow">Notifications</p>
              <h2>알림</h2>
            </div>
            <div className="notification-head-actions">
              <Button type="button" variant="ghost" size="sm" disabled={visibleItems.length === 0} onClick={clearVisible}>
                <Trash2 size={14} />
                알림 지우기
              </Button>
              <Button type="button" variant="secondary" size="icon" aria-label="알림 닫기" onClick={() => setOpen(false)}>
                <X size={15} />
              </Button>
            </div>
          </div>

          <div className="notification-summary">
            <NotificationMetric label="긴급" value={visibleItems.filter((item) => item.tone === 'danger').length} tone="danger" />
            <NotificationMetric label="확인" value={visibleItems.filter((item) => item.tone === 'warning').length} tone="warning" />
            <NotificationMetric label="기회" value={visibleItems.filter((item) => item.tone === 'positive').length} tone="positive" />
            <NotificationMetric label="전체" value={visibleItems.length} />
          </div>

          {visibleItems.length > 0 ? (
            <div className="notification-list">
              {visibleItems.map((item) => (
                <NotificationRow
                  key={item.id}
                  item={item}
                  adding={Boolean(item.candidate && addingSymbol === normalizeSymbol(item.candidate.symbol))}
                  onDismiss={dismiss}
                  onSelectSymbol={(symbol) => {
                    onSelectSymbol(symbol);
                    setOpen(false);
                  }}
                  onAddCandidate={onAddCandidate}
                  onRefreshSelectedCalendar={onRefreshSelectedCalendar}
                  onUpdateActionItem={onUpdateActionItem}
                  exiting={exitingKeys.has(notificationDismissKey(item))}
                />
              ))}
            </div>
          ) : (
            <div className="notification-empty">
              <CheckCircle2 size={22} />
              <p>확인할 알림이 없습니다.</p>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function NotificationMetric({
  label,
  value,
  tone,
}: {
  label: string;
  value: number;
  tone?: QueueItem['tone'];
}) {
  return (
    <div className={`notification-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value.toLocaleString()}</strong>
    </div>
  );
}

function NotificationRow({
  item,
  adding,
  exiting,
  onDismiss,
  onSelectSymbol,
  onAddCandidate,
  onRefreshSelectedCalendar,
  onUpdateActionItem,
}: {
  item: QueueItem;
  adding: boolean;
  exiting: boolean;
  onDismiss: (item: QueueItem) => void;
  onSelectSymbol: (symbol: string) => void;
  onAddCandidate?: (candidate: CandidateInsight) => Promise<void>;
  onRefreshSelectedCalendar?: () => Promise<void>;
  onUpdateActionItem?: (id: number, payload: AlertActionItemRequest) => Promise<void>;
}) {
  return (
    <div className={`notification-row ${item.tone} ${exiting ? 'is-exiting' : ''}`}>
      <div className="notification-icon">{notificationIcon(item.kind, item.tone)}</div>
      <div className="notification-main">
        <span>{item.meta}</span>
        <strong>{item.title}</strong>
        <p>{item.description}</p>
      </div>
      <div className="notification-row-actions">
        {item.actionItem ? (
          <>
            <Button type="button" variant="secondary" size="sm" onClick={() => onUpdateActionItem?.(item.actionItem!.id, { status: 'ACKNOWLEDGED' })}>
              확인
            </Button>
            <Button type="button" size="sm" onClick={() => onUpdateActionItem?.(item.actionItem!.id, { status: 'DONE' })}>
              완료
            </Button>
          </>
        ) : item.candidate ? (
          item.candidate.registered ? (
            <b className="queue-status">
              <CheckCircle2 size={14} />
              등록
            </b>
          ) : (
            <Button type="button" variant="secondary" size="sm" disabled={adding} onClick={() => onAddCandidate?.(item.candidate!)}>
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
        <Button type="button" variant="ghost" size="icon" aria-label="알림 지우기" onClick={() => onDismiss(item)}>
          <X size={14} />
        </Button>
      </div>
    </div>
  );
}

function notificationStorageKey(scope: string) {
  return `stock-watcher.notifications.dismissed.${scope}`;
}

function notificationDismissKey(item: QueueItem) {
  return [item.id, item.kind, item.tone, item.meta, item.title]
    .map((value) => String(value ?? '').trim())
    .join('|');
}

function notificationErrorFingerprint(value: string) {
  return value
    .trim()
    .toLowerCase()
    .replace(/\(conn=\d+\)/g, '(conn=*)')
    .replace(/\b(connection|session|request|trace|span|thread|process)[\s_-]*id\s*[=:]\s*[a-z0-9._:-]+/g, '$1 id=*')
    .replace(/\b[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\b/g, '<uuid>')
    .replace(/\b\d{4}-\d{2}-\d{2}[t ]\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:z|[+-]\d{2}:?\d{2})?\b/g, '<timestamp>')
    .replace(/\s+/g, ' ');
}

function readDismissedKeys(storageKey: string) {
  if (typeof window === 'undefined') {
    return new Set<string>();
  }
  try {
    const raw = window.localStorage.getItem(storageKey);
    const parsed = raw ? (JSON.parse(raw) as unknown) : null;
    return new Set(Array.isArray(parsed) ? parsed.filter((item): item is string => typeof item === 'string') : []);
  } catch {
    return new Set<string>();
  }
}

function writeDismissedKeys(storageKey: string, keys: Set<string>) {
  if (typeof window === 'undefined') {
    return;
  }
  try {
    window.localStorage.setItem(storageKey, JSON.stringify([...keys].slice(-200)));
  } catch {
    // 알림 숨김은 편의 상태이므로 저장 실패 시 현재 세션 상태만 유지합니다.
  }
}

function cappedDismissedKeys(keys: Set<string>) {
  return new Set([...keys].slice(-200));
}

function notificationIcon(kind: QueueItem['kind'], tone: QueueItem['tone']) {
  const className = `queue-icon ${tone}`;
  switch (kind) {
    case 'system':
      return <AlertTriangle className={className} size={16} />;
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
