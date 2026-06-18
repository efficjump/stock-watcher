import { ArrowDownRight, ArrowUpRight, CircleDot, Clock3, Radar } from 'lucide-react';
import { chartIntervalLabel, chartRangeLabel } from '../lib/chartOptions';
import { stockDisplayName } from '../lib/display';
import type { SignalTimelineItem, StockTarget } from '../types/api';

interface Props {
  stock?: StockTarget | null;
  items: SignalTimelineItem[];
  loading?: boolean;
}

export function SignalTimelinePanel({ stock, items, loading = false }: Props) {
  const visibleItems = items.slice(0, 20);

  return (
    <section className="panel signal-timeline-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Signal Timeline</p>
          <h2>매수/매도 신호 타임라인</h2>
        </div>
        <div className="timeline-summary">
          <Radar size={16} />
          <span>{stockDisplayName(stock, '선택 없음')}</span>
        </div>
      </div>

      {visibleItems.length > 0 ? (
        <div className="signal-timeline-list" aria-busy={loading}>
          {visibleItems.map((item) => (
            <article key={item.id} className={`signal-timeline-item ${toneClass(item.severity)} ${directionClass(item.direction)}`}>
              <div className="timeline-icon">{timelineIcon(item)}</div>
              <div className="timeline-body">
                <div className="timeline-title-row">
                  <strong>{item.title}</strong>
                  <span className={`timeline-badge ${toneClass(item.severity)}`}>{item.actionLabel}</span>
                </div>
                <p>{item.message}</p>
                <div className="timeline-meta">
                  <span>
                    <Clock3 size={13} />
                    {formatDate(item.createdAt)}
                  </span>
                  <span>기준 {signalBasis(item)}</span>
                  <span>현재가 {formatNumber(item.price)}</span>
                  <span>변동률 {formatPercent(item.changePercent)}</span>
                </div>
              </div>
              <div className="timeline-score">
                <span>점수</span>
                <b>{formatNumber(item.score)}</b>
                {item.recommendationLevel != null && <small>Lv {item.recommendationLevel}</small>}
              </div>
            </article>
          ))}
        </div>
      ) : (
        <div className="empty-state compact">
          <CircleDot size={24} />
          <p>{loading ? '신호를 불러오는 중입니다.' : '아직 기록된 신호가 없습니다.'}</p>
        </div>
      )}
    </section>
  );
}

function timelineIcon(item: SignalTimelineItem) {
  if (item.direction === 'BUY') {
    return <ArrowUpRight size={18} />;
  }
  if (item.direction === 'SELL') {
    return <ArrowDownRight size={18} />;
  }
  return <CircleDot size={18} />;
}

function toneClass(severity?: string | null) {
  if (severity === 'positive' || severity === 'warning' || severity === 'danger') {
    return severity;
  }
  return 'neutral';
}

function directionClass(direction?: string | null) {
  if (direction === 'BUY' || direction === 'SELL') {
    return direction.toLowerCase();
  }
  return 'watch';
}

function formatDate(value?: string | null) {
  if (!value) {
    return '-';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '-';
  }
  return new Intl.DateTimeFormat('ko-KR', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}

function signalBasis(item: SignalTimelineItem) {
  if (!item.chartRange && !item.chartInterval) {
    return '기록 없음';
  }
  return `${chartRangeLabel(item.chartRange)} · ${chartIntervalLabel(item.chartInterval)}`;
}

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return `${value.toFixed(2)}%`;
}

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 2 }).format(value);
}
