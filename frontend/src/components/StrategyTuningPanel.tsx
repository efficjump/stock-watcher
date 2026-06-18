import { BrainCircuit, CheckCircle2, RefreshCw, SlidersHorizontal } from 'lucide-react';
import type { StrategyTuningRun } from '../types/api';
import { MarkdownText } from './MarkdownText';
import { Button } from './ui/button';

interface Props {
  runs: StrategyTuningRun[];
  running?: boolean;
  applyingId?: number | null;
  onSuggest: (includeAi: boolean) => Promise<void>;
  onApply: (runId: number) => Promise<void>;
}

export function StrategyTuningPanel({ runs, running = false, applyingId = null, onSuggest, onApply }: Props) {
  const latest = runs[0] ?? null;

  return (
    <section className="panel strategy-tuning-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Strategy Tuning</p>
          <h2>백테스트 기반 자동 튜닝</h2>
        </div>
        <div className="button-row">
          <Button type="button" variant="secondary" disabled={running} onClick={() => onSuggest(false)}>
            <SlidersHorizontal size={15} />
            제안
          </Button>
          <Button type="button" disabled={running} onClick={() => onSuggest(true)}>
            {running ? <RefreshCw className="spin" size={15} /> : <BrainCircuit size={15} />}
            AI 제안
          </Button>
        </div>
      </div>

      {latest ? (
        <>
          <div className="tuning-summary">
            <strong>{latest.summary}</strong>
            <span>{formatDate(latest.createdAt)} · {latest.applied ? '적용됨' : '미적용'}</span>
            {latest.aiInsight && <MarkdownText value={latest.aiInsight} />}
          </div>
          <div className="tuning-list">
            {latest.recommendations.slice(0, 8).map((item) => (
              <div className={`tuning-row ${item.action.toLowerCase()}`} key={item.indicatorCode}>
                <div>
                  <span>{item.action} · 효과 {formatPercent(item.effectivenessScore)}</span>
                  <strong>{item.indicatorName}</strong>
                  <small>{item.reason}</small>
                </div>
                <b>{item.currentWeight.toFixed(2)} → {item.suggestedWeight.toFixed(2)}</b>
              </div>
            ))}
          </div>
          <Button type="button" variant="secondary" disabled={latest.applied || applyingId === latest.id} onClick={() => onApply(latest.id)}>
            {applyingId === latest.id ? <RefreshCw className="spin" size={15} /> : <CheckCircle2 size={15} />}
            {latest.applied ? '적용 완료' : '설정에 적용'}
          </Button>
        </>
      ) : (
        <div className="empty-state compact">
          <p>백테스트를 실행한 뒤 튜닝 제안을 만들 수 있습니다.</p>
        </div>
      )}
    </section>
  );
}

function formatDate(value?: string | null) {
  if (!value) return '-';
  return new Date(value).toLocaleString(undefined, { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
}

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${(value * 100).toLocaleString(undefined, { maximumFractionDigits: 1 })}%`;
}
