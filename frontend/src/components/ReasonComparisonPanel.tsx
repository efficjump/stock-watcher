import { BrainCircuit, Newspaper, ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import type { AnalysisResponse, AssetPosition, ThemeNewsItem } from '../types/api';
import { MarkdownText } from './MarkdownText';

interface Props {
  analysis?: AnalysisResponse | null;
  position?: AssetPosition | null;
  articles: ThemeNewsItem[];
}

export function ReasonComparisonPanel({ analysis, position, articles }: Props) {
  const newsScore = averageImpact(articles);
  return (
    <section className="panel reason-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Reason Matrix</p>
          <h2>판단 근거 비교</h2>
        </div>
        <BrainCircuit size={18} />
      </div>

      <div className="reason-grid">
        <ReasonCard
          icon={<BrainCircuit size={16} />}
          title="기술 신호"
          tone={toneFromScore(analysis?.signalScore)}
          metric={analysis ? `${analysis.recommendationLevel}단계 · ${formatSigned(analysis.signalScore)}` : '-'}
          body={analysis?.summary ?? '아직 분석 결과가 없습니다.'}
        />
        <ReasonCard
          icon={<Newspaper size={16} />}
          title="뉴스 영향"
          tone={toneFromScore(newsScore)}
          metric={`${impactLabel(newsScore)} · ${formatSigned(newsScore)}`}
          body={topNewsReason(articles)}
        />
        <ReasonCard
          icon={<ShieldCheck size={16} />}
          title="보유 상태"
          tone={positionTone(position)}
          metric={position?.managementSignal ?? '보유 없음'}
          body={position?.managementSummary ?? '보유 수량과 평균단가를 입력하면 포지션 기준 판단이 표시됩니다.'}
        />
      </div>
    </section>
  );
}

function ReasonCard({
  icon,
  title,
  tone,
  metric,
  body,
}: {
  icon: ReactNode;
  title: string;
  tone: string;
  metric: string;
  body: string;
}) {
  return (
    <div className={`reason-card ${tone}`}>
      <div>
        {icon}
        <span>{title}</span>
      </div>
      <strong>{metric}</strong>
      <div className="reason-card-body">
        <MarkdownText value={body} compact />
      </div>
    </div>
  );
}

function averageImpact(articles: ThemeNewsItem[]) {
  const scores = articles.map((article) => article.impactScore).filter((score): score is number => score != null && Number.isFinite(score));
  if (scores.length === 0) return null;
  return scores.reduce((sum, score) => sum + score, 0) / scores.length;
}

function topNewsReason(articles: ThemeNewsItem[]) {
  const top = [...articles]
    .filter((article) => article.impactScore != null)
    .sort((left, right) => Math.abs(right.impactScore ?? 0) - Math.abs(left.impactScore ?? 0))[0];
  if (!top) return '관련 기사 영향 점수가 아직 없습니다.';
  return top.impactReason || top.title;
}

function toneFromScore(score?: number | null) {
  if (score == null || Number.isNaN(score)) return 'neutral';
  if (score > 0.15) return 'positive';
  if (score < -0.15) return 'danger';
  return 'neutral';
}

function positionTone(position?: AssetPosition | null) {
  if (!position?.hasPosition) return 'neutral';
  if (position.positionStatus === '높음' || position.managementSignal?.includes('손절') || position.managementSignal?.includes('축소')) {
    return 'danger';
  }
  if (position.managementSignal?.includes('유지') || position.managementSignal?.includes('보호')) {
    return 'positive';
  }
  return 'neutral';
}

function impactLabel(score?: number | null) {
  if (score == null || Number.isNaN(score)) return '대기';
  if (score > 0.15) return '호재 우위';
  if (score < -0.15) return '악재 우위';
  return '중립';
}

function formatSigned(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}`;
}
