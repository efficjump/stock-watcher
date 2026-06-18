import { Activity, ArrowUpDown, Plus, RefreshCw, Search, X } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { stockDisplayName, stockSecondaryLabel } from '../lib/display';
import type { StockTarget, StockTargetRequest } from '../types/api';
import { StockForm } from './StockForm';
import { Button } from './ui/button';

interface Props {
  stocks: StockTarget[];
  selectedId?: number | null;
  loading: boolean;
  onSelect: (id: number) => void;
  onCreate: (payload: StockTargetRequest) => Promise<void>;
  variant?: 'rail';
}

export function TargetList({ stocks, selectedId, loading, onSelect, onCreate, variant }: Props) {
  const [showAddDialog, setShowAddDialog] = useState(false);
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<WatchlistFilter>('all');
  const [sortMode, setSortMode] = useState<WatchlistSort>('name');
  const panelClassName = [
    'panel',
    'target-panel',
    variant === 'rail' ? 'target-panel-rail' : '',
  ]
    .filter(Boolean)
    .join(' ');

  useEffect(() => {
    if (!showAddDialog) {
      return undefined;
    }
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setShowAddDialog(false);
      }
    };
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [showAddDialog]);

  const visibleStocks = useMemo(
    () => sortAndFilterStocks(stocks, query, filter, sortMode),
    [stocks, query, filter, sortMode],
  );

  const create = async (payload: StockTargetRequest) => {
    await onCreate(payload);
    setShowAddDialog(false);
  };

  return (
    <section className={panelClassName}>
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Watchlist</p>
          <h2>관심종목</h2>
        </div>
        <div className="button-row">
          {loading && <RefreshCw className="spin" size={18} />}
          <Button type="button" variant="secondary" size="icon" aria-label="종목 등록" onClick={() => setShowAddDialog(true)}>
            <Plus size={16} />
          </Button>
        </div>
      </div>

      <div className="watchlist-summary">
        <span>{stocks.length}개 추적</span>
        <span>{stocks.filter((stock) => stock.active).length}개 실시간</span>
        <span>{stocks.filter((stock) => stock.lastRecommendationLevel != null).length}개 신호</span>
      </div>

      <div className="watchlist-tools">
        <label className="watchlist-search">
          <Search size={15} />
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="종목 검색"
            aria-label="관심종목 검색"
          />
        </label>
        <label className="watchlist-select">
          <span>필터</span>
          <select value={filter} onChange={(event) => setFilter(event.target.value as WatchlistFilter)}>
            <option value="all">전체</option>
            <option value="active">실시간</option>
            <option value="signal">신호 있음</option>
            <option value="actionable">액션 필요</option>
            <option value="pending">분석 대기</option>
          </select>
        </label>
        <label className="watchlist-select">
          <span>
            <ArrowUpDown size={13} />
            정렬
          </span>
          <select value={sortMode} onChange={(event) => setSortMode(event.target.value as WatchlistSort)}>
            <option value="name">이름</option>
            <option value="level">신호 단계</option>
            <option value="change">변동률</option>
            <option value="updated">최근 분석</option>
            <option value="price">가격</option>
          </select>
        </label>
      </div>

      <div className="target-list">
        {visibleStocks.map((stock) => (
          <button
            key={stock.id}
            type="button"
            className={stock.id === selectedId ? 'target-row selected' : 'target-row'}
            onClick={() => onSelect(stock.id)}
          >
            <div>
              <strong>{stockDisplayName(stock)}</strong>
              <span>{stockSecondaryLabel(stock, '정보 없음')}</span>
            </div>
            <div className="target-meta">
              <span>{formatPrice(stock.lastPrice, stock.currency)}</span>
              <LevelBadge level={stock.lastRecommendationLevel} />
            </div>
          </button>
        ))}
      </div>

      {stocks.length === 0 && (
        <div className="empty-state">
          <Activity size={24} />
          <p>첫 종목을 추가하세요.</p>
        </div>
      )}
      {stocks.length > 0 && visibleStocks.length === 0 && (
        <div className="empty-state compact">
          <p>조건에 맞는 종목이 없습니다.</p>
        </div>
      )}

      {showAddDialog && (
        <div
          className="stock-dialog-backdrop"
          role="presentation"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) {
              setShowAddDialog(false);
            }
          }}
        >
          <div className="stock-dialog" role="dialog" aria-modal="true" aria-labelledby="stock-dialog-title">
            <div className="stock-dialog-header">
              <div>
                <p className="eyebrow">Watchlist</p>
                <h2 id="stock-dialog-title">종목 등록</h2>
              </div>
              <Button type="button" variant="secondary" size="icon" aria-label="종목 등록 닫기" onClick={() => setShowAddDialog(false)}>
                <X size={16} />
              </Button>
            </div>
            <div className="stock-dialog-body">
              <StockForm onSubmit={create} />
            </div>
          </div>
        </div>
      )}
    </section>
  );
}

type WatchlistFilter = 'all' | 'active' | 'signal' | 'actionable' | 'pending';
type WatchlistSort = 'name' | 'level' | 'change' | 'updated' | 'price';

function sortAndFilterStocks(
  stocks: StockTarget[],
  query: string,
  filter: WatchlistFilter,
  sortMode: WatchlistSort,
) {
  const normalizedQuery = query.trim().toLowerCase();
  return [...stocks]
    .filter((stock) => {
      const matchesQuery =
        !normalizedQuery ||
        stock.symbol.toLowerCase().includes(normalizedQuery) ||
        (stock.name ?? '').toLowerCase().includes(normalizedQuery) ||
        (stock.exchangeName ?? '').toLowerCase().includes(normalizedQuery);
      if (!matchesQuery) {
        return false;
      }
      switch (filter) {
        case 'active':
          return stock.active;
        case 'signal':
          return stock.lastRecommendationLevel != null;
        case 'actionable':
          return stock.lastRecommendationAction != null && stock.lastRecommendationAction !== 'HOLD';
        case 'pending':
          return stock.active && !stock.lastAnalyzedAt;
        default:
          return true;
      }
    })
    .sort((left, right) => compareStocks(left, right, sortMode));
}

function compareStocks(left: StockTarget, right: StockTarget, sortMode: WatchlistSort) {
  switch (sortMode) {
    case 'level':
      return (right.lastRecommendationLevel ?? 0) - (left.lastRecommendationLevel ?? 0) || compareName(left, right);
    case 'change':
      return (right.lastChangePercent ?? Number.NEGATIVE_INFINITY) - (left.lastChangePercent ?? Number.NEGATIVE_INFINITY) || compareName(left, right);
    case 'updated':
      return toTimestamp(right.lastAnalyzedAt) - toTimestamp(left.lastAnalyzedAt) || compareName(left, right);
    case 'price':
      return (right.lastPrice ?? Number.NEGATIVE_INFINITY) - (left.lastPrice ?? Number.NEGATIVE_INFINITY) || compareName(left, right);
    default:
      return compareName(left, right);
  }
}

function compareName(left: StockTarget, right: StockTarget) {
  return stockDisplayName(left, '').localeCompare(stockDisplayName(right, '')) || left.symbol.localeCompare(right.symbol);
}

function toTimestamp(value?: string | null) {
  if (!value) {
    return 0;
  }
  const timestamp = new Date(value).getTime();
  return Number.isNaN(timestamp) ? 0 : timestamp;
}

function LevelBadge({ level }: { level?: number | null }) {
  if (!level) {
    return <span className="level neutral">-</span>;
  }
  return <span className={`level level-${level}`}>{level}</span>;
}

function formatPrice(value?: number | null, currency?: string | null) {
  if (value == null) {
    return '-';
  }
  const absolute = Math.abs(value);
  const maximumFractionDigits = currency === 'KRW' || absolute >= 1000 ? 0 : absolute >= 100 ? 2 : absolute >= 1 ? 3 : 4;
  return `${currency ? `${currency} ` : ''}${value.toLocaleString(undefined, { maximumFractionDigits })}`;
}
