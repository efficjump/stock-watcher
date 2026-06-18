import { AlertTriangle, BellRing, CheckCircle2, Gauge, ListPlus, TrendingUp, WalletCards } from 'lucide-react';
import type { ReactNode } from 'react';
import { useMemo } from 'react';
import { normalizeSymbol, symbolDisplayName, symbolDisplayText, type SymbolDisplayLookup } from '../lib/display';
import type { CandidateInsight, PortfolioDashboard } from '../types/api';
import { Button } from './ui/button';

interface Props {
  dashboard?: PortfolioDashboard | null;
  symbolDisplayLookup?: SymbolDisplayLookup;
  addingSymbol?: string | null;
  onAddCandidate?: (candidate: CandidateInsight) => Promise<void>;
}

export function PortfolioDashboardPanel({ dashboard, symbolDisplayLookup, addingSymbol, onAddCandidate }: Props) {
  const dashboardSymbolLookup = useMemo(() => {
    const next = new Map(symbolDisplayLookup ? Array.from(symbolDisplayLookup.entries()) : []);
    dashboard?.promotionCandidates.forEach((candidate) => {
      const key = normalizeSymbol(candidate.symbol);
      if (key && candidate.name?.trim()) {
        next.set(key, candidate.name.trim());
      }
    });
    return next;
  }, [dashboard?.promotionCandidates, symbolDisplayLookup]);

  if (!dashboard) {
    return (
      <section className="panel portfolio-dashboard-panel">
        <div className="empty-state compact">
          <p>포트폴리오 인사이트를 불러오는 중입니다.</p>
        </div>
      </section>
    );
  }

  return (
    <section className="panel portfolio-dashboard-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Portfolio Radar</p>
          <h2>리스크·후보 대시보드</h2>
        </div>
        <Gauge size={18} />
      </div>

      <div className="portfolio-metric-grid">
        <Metric icon={<WalletCards size={16} />} label="평가금액" value={formatMoney(dashboard.marketValue)} />
        <Metric icon={<TrendingUp size={16} />} label="평가손익" value={formatSignedMoney(dashboard.unrealizedProfitAmount)} tone={Number(dashboard.unrealizedProfitAmount ?? 0) < 0 ? 'danger' : 'positive'} />
        <Metric icon={<Gauge size={16} />} label="리스크" value={`${formatNumber(dashboard.riskScore)}점`} tone={Number(dashboard.riskScore ?? 0) >= 55 ? 'danger' : 'positive'} />
        <Metric icon={<BellRing size={16} />} label="활성 알림" value={`${dashboard.alerts.length}개`} tone={dashboard.alerts.some((alert) => alert.severity === 'danger') ? 'danger' : undefined} />
      </div>

      <div className="portfolio-insight-grid">
        <InsightBlock icon={<AlertTriangle size={16} />} title="감시 알림">
          {dashboard.alerts.length > 0 ? (
            dashboard.alerts.slice(0, 5).map((alert) => {
              const symbolName = alert.symbol ? symbolDisplayName(alert.symbol, dashboardSymbolLookup) : '';
              const message = symbolDisplayText(alert.message, dashboardSymbolLookup);
              const prefix = symbolName && !message.startsWith(symbolName) ? `${symbolName} · ` : '';
              return (
                <div className={`insight-row ${alert.severity}`} key={alert.id}>
                  <strong>{symbolDisplayText(alert.title, dashboardSymbolLookup)}</strong>
                  <span>{prefix}{message}</span>
                </div>
              );
            })
          ) : (
            <p className="muted-note">현재 강한 위험/기회 알림은 없습니다.</p>
          )}
        </InsightBlock>

        <InsightBlock icon={<ListPlus size={16} />} title="자동 승격 후보">
          {dashboard.promotionCandidates.length > 0 ? (
            dashboard.promotionCandidates.slice(0, 5).map((candidate) => {
              const adding = addingSymbol === normalizeSymbol(candidate.symbol);
              return (
                <div className="candidate-promo-row" key={candidate.symbol}>
                  <div>
                    <strong>{candidate.name || symbolDisplayName(candidate.symbol, dashboardSymbolLookup, '종목명 미확인')}</strong>
                    <span>{candidate.themeName || '테마'} · {candidate.detections}회 포착 · {formatPercent(candidate.averageThemeRelevanceScore)}</span>
                  </div>
                  {candidate.registered ? (
                    <b>
                      <CheckCircle2 size={14} />
                      등록
                    </b>
                  ) : (
                    <Button type="button" variant="secondary" size="sm" disabled={adding} onClick={() => onAddCandidate?.(candidate)}>
                      <ListPlus size={14} />
                      {adding ? '추가 중' : '추가'}
                    </Button>
                  )}
                </div>
              );
            })
          ) : (
            <p className="muted-note">반복 포착된 미등록 후보가 아직 없습니다.</p>
          )}
        </InsightBlock>

        <InsightBlock icon={<WalletCards size={16} />} title="노출 분포">
          {dashboard.exposures.length > 0 ? (
            dashboard.exposures.slice(0, 5).map((exposure) => (
              <div className="exposure-row" key={`${exposure.type}-${exposure.name}`}>
                <span>{exposure.name}</span>
                <strong>{formatPercentValue(exposure.percent)}</strong>
              </div>
            ))
          ) : (
            <p className="muted-note">보유 자산을 입력하면 노출 분포가 표시됩니다.</p>
          )}
        </InsightBlock>

        <InsightBlock icon={<TrendingUp size={16} />} title="테마 성과">
          {dashboard.themePerformance.length > 0 ? (
            dashboard.themePerformance.slice(0, 5).map((theme) => (
              <div className="theme-performance-row" key={theme.themeId}>
                <div>
                  <strong>{theme.themeName}</strong>
                <span>매수 신호 {formatPercentValue(theme.buySignalRate)} · 후보 {theme.candidateCount}개</span>
                </div>
                <b>{theme.topSymbol ? `${symbolDisplayName(theme.topSymbol, dashboardSymbolLookup)} ${formatSignedPercent(theme.topReturnPercent)}` : '-'}</b>
              </div>
            ))
          ) : (
            <p className="muted-note">테마 리서치를 실행하면 성과 추적이 표시됩니다.</p>
          )}
        </InsightBlock>
      </div>
    </section>
  );
}

function InsightBlock({ icon, title, children }: { icon: ReactNode; title: string; children: ReactNode }) {
  return (
    <div className="insight-block">
      <div className="insight-block-title">
        {icon}
        <strong>{title}</strong>
      </div>
      <div className="insight-block-list">{children}</div>
    </div>
  );
}

function Metric({ icon, label, value, tone }: { icon: ReactNode; label: string; value: string; tone?: 'positive' | 'danger' }) {
  return (
    <div className={`portfolio-metric ${tone ?? ''}`}>
      <span>{icon}{label}</span>
      <strong>{value}</strong>
    </div>
  );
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

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: 1 });
}

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${(value * 100).toLocaleString(undefined, { maximumFractionDigits: 0 })}%`;
}

function formatPercentValue(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${value.toLocaleString(undefined, { maximumFractionDigits: 1 })}%`;
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 1 })}%`;
}
