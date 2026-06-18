import { Bot, Crosshair, RefreshCw, Shield, Target, ToggleLeft, ToggleRight, Zap } from 'lucide-react';
import type { ReactNode } from 'react';
import { chartIntervalLabel, chartRangeLabel } from '../lib/chartOptions';
import type { AnalysisResponse, IndicatorSetting, StockTarget, TradePlan } from '../types/api';
import { MarkdownText } from './MarkdownText';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  indicatorSettings?: IndicatorSetting[];
  savingIndicatorId?: number | null;
  loading: boolean;
  runMode?: 'basic' | 'ai' | null;
  onAnalyze: (includeAi: boolean) => Promise<void>;
  onToggleIndicator?: (code: string) => Promise<void>;
}

export function AnalysisPanel({
  stock,
  analysis,
  indicatorSettings = [],
  savingIndicatorId,
  loading,
  runMode,
  onAnalyze,
  onToggleIndicator,
}: Props) {
  const basicBusy = loading && runMode !== 'ai';
  const aiBusy = loading && runMode === 'ai';
  const settingByCode = new Map(indicatorSettings.map((setting) => [indicatorCodeKey(setting.code), setting]));

  return (
    <section className="panel analysis-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Recommendation</p>
          <h2>매수/매도 판단</h2>
        </div>
        <div className="button-row">
          <Button type="button" variant="secondary" disabled={!stock || loading} onClick={() => onAnalyze(false)}>
            <RefreshCw className={basicBusy ? 'spin' : undefined} size={16} />
            {basicBusy ? '분석 중' : '분석'}
          </Button>
          <Button type="button" disabled={!stock || loading} onClick={() => onAnalyze(true)}>
            {aiBusy ? <RefreshCw className="spin" size={16} /> : <Bot size={16} />}
            {aiBusy ? 'AI 분석 중' : 'AI 포함'}
          </Button>
        </div>
      </div>

      {analysis ? (
        <>
          {analysis.tradePlan && <TradePlanCard plan={analysis.tradePlan} price={analysis.price} />}

          <div className="recommendation">
            <div className={`level big level-${analysis.recommendationLevel}`}>{analysis.recommendationLevel}</div>
            <div>
              <strong>{analysis.tradePlan?.nowActionLabel ?? actionLabel(analysis.recommendationAction)}</strong>
              <span>{analysis.summary}</span>
            </div>
          </div>

          <div className="metric-grid">
            <Metric label="현재가" value={formatNumber(analysis.price)} />
            <Metric label="변동률" value={`${formatNumber(analysis.changePercent)}%`} />
            <Metric label="점수" value={formatNumber(analysis.signalScore)} />
            <Metric label="신뢰도" value={`${formatNumber(analysis.confidence * 100)}%`} />
            <Metric label="분석 기준" value={analysisBasis(analysis)} />
          </div>

          <div className="signal-list">
            {analysis.indicators.map((signal) => {
              const setting = settingByCode.get(indicatorCodeKey(signal.code));
              const applied = setting?.enabled ?? true;
              const busy = setting != null && savingIndicatorId === setting.id;
              const canToggle = Boolean(onToggleIndicator && setting && !busy);
              const statusLabel = busy ? '저장 중' : applied ? '적용' : '미적용';

              return (
                <button
                  key={signal.code}
                  type="button"
                  className={`signal-row signal-toggle-row ${applied ? 'applied' : 'inactive'}`}
                  disabled={!canToggle}
                  aria-pressed={applied}
                  aria-busy={busy}
                  onClick={() => {
                    if (onToggleIndicator) {
                      void onToggleIndicator(signal.code);
                    }
                  }}
                >
                  <div className="signal-main">
                    <div className="signal-title">
                      <strong>{signal.name}</strong>
                      <span className={`indicator-state ${applied ? 'applied' : 'inactive'}`}>
                        {applied ? <ToggleRight size={14} /> : <ToggleLeft size={14} />}
                        {statusLabel}
                      </span>
                    </div>
                    <span>{signal.explanation}</span>
                  </div>
                  <div className="signal-score">
                    <span>{signal.recommendation}</span>
                    <b>{formatNumber(signal.score)}</b>
                  </div>
                </button>
              );
            })}
          </div>

          {analysis.aiInsight && (
            <div className="ai-note">
              <div className="section-title">
                <Zap size={16} />
                AI 분석
              </div>
              <MarkdownText value={analysis.aiInsight} />
            </div>
          )}
        </>
      ) : (
        <div className="empty-state">
          <Bot size={26} />
          <p>분석 대기 중입니다.</p>
        </div>
      )}
    </section>
  );
}

function indicatorCodeKey(code?: string | null) {
  return code?.trim().toUpperCase() ?? '';
}

function TradePlanCard({ plan, price }: { plan: TradePlan; price?: number | null }) {
  return (
    <div className={`trade-plan action-${plan.nowAction.toLowerCase()}`}>
      <div className="trade-plan-main">
        <div>
          <p className="eyebrow">지금 판단</p>
          <strong>{plan.nowActionLabel}</strong>
          <span>{plan.marketBias} · 현재가 {formatNumber(price)}</span>
        </div>
        <div className="trade-action-badge">{plan.nowActionLabel}</div>
      </div>

      <div className="trade-grid">
        <TradeMetric icon={<Crosshair size={16} />} label="매수 타이밍" value={plan.buyTiming} />
        <TradeMetric icon={<Shield size={16} />} label="매도/손절 타이밍" value={plan.sellTiming} />
        <TradePrice label="진입 구간" value={formatRange(plan.entryFrom, plan.entryTo)} />
        <TradePrice label="손절가" value={formatNumber(plan.stopLoss)} tone="danger" />
        <TradePrice label="1차 익절" value={formatNumber(plan.takeProfit1)} tone="positive" />
        <TradePrice label="2차 익절" value={formatNumber(plan.takeProfit2)} tone="positive" />
        <TradePrice label="추적 손절" value={formatNumber(plan.trailingStop)} />
        <TradePrice label="손익비" value={plan.riskReward == null ? '-' : `${formatNumber(plan.riskReward)} : 1`} />
      </div>

      <div className="plan-foot">
        <div>
          <Target size={16} />
          <span>{plan.invalidation}</span>
        </div>
        <ul>
          {plan.reasons.map((reason) => (
            <li key={reason}>{reason}</li>
          ))}
        </ul>
      </div>
    </div>
  );
}

function TradeMetric({ icon, label, value }: { icon: ReactNode; label: string; value: string }) {
  return (
    <div className="trade-metric wide">
      <div className="trade-metric-label">
        {icon}
        <span>{label}</span>
      </div>
      <strong>{value}</strong>
    </div>
  );
}

function TradePrice({ label, value, tone }: { label: string; value: string; tone?: 'danger' | 'positive' }) {
  return (
    <div className={`trade-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function Metric({ label, value }: { label: string; value: string }) {
  return (
    <div className="metric">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function analysisBasis(analysis: AnalysisResponse) {
  if (!analysis.chartRange && !analysis.chartInterval) {
    return '기록 없음';
  }
  return `${chartRangeLabel(analysis.chartRange)} · ${chartIntervalLabel(analysis.chartInterval)}`;
}

function actionLabel(action?: string) {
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

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return value.toLocaleString(undefined, { maximumFractionDigits: 4 });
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
