import { AlertTriangle, Bot, CheckCircle2, Newspaper, Shield, SlidersHorizontal } from 'lucide-react';
import type { ReactNode } from 'react';
import type { AnalysisResponse, AssetPosition, ChartEvent, StockTarget, ThemeNewsItem } from '../types/api';
import { MarkdownText } from './MarkdownText';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  position?: AssetPosition | null;
  articles?: ThemeNewsItem[];
  events?: ChartEvent[];
  compact?: boolean;
  loading?: boolean;
  onAnalyzeAi?: () => Promise<void>;
}

type Direction = -1 | 0 | 1;
type ConflictTone = 'positive' | 'warning' | 'danger' | 'neutral';

interface ConflictRow {
  id: string;
  title: string;
  value: string;
  detail: string;
  tone: ConflictTone;
  icon: ReactNode;
}

export function SignalConflictPanel({
  stock,
  analysis,
  position,
  articles = [],
  events = [],
  compact = false,
  loading = false,
  onAnalyzeAi,
}: Props) {
  const summary = buildConflictSummary({ analysis, position, articles, events });

  return (
    <section className={compact ? 'signal-conflict-panel compact' : 'panel signal-conflict-panel'}>
      {!compact && (
        <div className="panel-heading">
          <div>
            <p className="eyebrow">Signal Consensus</p>
            <h2>신호 충돌 해석</h2>
          </div>
          <AlertTriangle size={18} />
        </div>
      )}

      {stock && analysis ? (
        <>
          <div className={`conflict-summary ${summary.tone}`}>
            <div>
              {summary.icon}
              <span>{summary.label}</span>
            </div>
            <strong>{summary.title}</strong>
            <p>{summary.description}</p>
          </div>

          <div className="conflict-row-list">
            {summary.rows.map((row) => (
              <div className={`conflict-row ${row.tone}`} key={row.id}>
                <div className="conflict-row-icon">{row.icon}</div>
                <div>
                  <span>{row.title}</span>
                  <strong>{row.value}</strong>
                  <p>{row.detail}</p>
                </div>
              </div>
            ))}
          </div>

          {analysis.aiInsight ? (
            <div className="conflict-ai-note">
              <MarkdownText value={analysis.aiInsight} compact />
            </div>
          ) : onAnalyzeAi ? (
            <Button type="button" variant="secondary" disabled={loading} onClick={onAnalyzeAi}>
              <Bot size={15} />
              AI로 반대 시나리오 보강
            </Button>
          ) : null}
        </>
      ) : (
        <div className="empty-state compact">
          <p>분석을 실행하면 기술 신호, 뉴스, 보유 리스크의 충돌 여부가 정리됩니다.</p>
        </div>
      )}
    </section>
  );
}

function buildConflictSummary({
  analysis,
  position,
  articles,
  events,
}: {
  analysis?: AnalysisResponse | null;
  position?: AssetPosition | null;
  articles: ThemeNewsItem[];
  events: ChartEvent[];
}) {
  const technicalDirection = recommendationDirection(analysis?.recommendationAction, analysis?.tradePlan?.nowAction);
  const indicatorCounts = indicatorDirectionCounts(analysis);
  const news = newsDirection(articles, events);
  const positionDirection = positionRiskDirection(analysis, position);
  const conflicts = [
    technicalDirection !== 0 && news.direction !== 0 && technicalDirection !== news.direction,
    technicalDirection !== 0 && positionDirection.direction !== 0 && technicalDirection !== positionDirection.direction,
    news.direction !== 0 && positionDirection.direction !== 0 && news.direction !== positionDirection.direction,
  ].filter(Boolean).length;
  const aligned = [technicalDirection, news.direction, positionDirection.direction].filter((value) => value !== 0);
  const alignedCount = aligned.length > 1 && aligned.every((value) => value === aligned[0]) ? aligned.length : 0;

  const rows: ConflictRow[] = [
    {
      id: 'technical',
      title: '기술 지표',
      value: directionLabel(technicalDirection, '중립'),
      detail: `상승 신호 ${indicatorCounts.positive}개 · 하락 신호 ${indicatorCounts.negative}개 · 중립 ${indicatorCounts.neutral}개`,
      tone: directionTone(technicalDirection),
      icon: <SlidersHorizontal size={16} />,
    },
    {
      id: 'news',
      title: '뉴스·테마',
      value: directionLabel(news.direction, '영향 혼재'),
      detail: news.detail,
      tone: directionTone(news.direction),
      icon: <Newspaper size={16} />,
    },
    {
      id: 'position',
      title: '보유 리스크',
      value: positionDirection.label,
      detail: positionDirection.detail,
      tone: positionDirection.tone,
      icon: <Shield size={16} />,
    },
  ];

  if (conflicts > 0) {
    return {
      tone: 'warning' as ConflictTone,
      icon: <AlertTriangle size={16} />,
      label: '조건부 판단',
      title: '신호가 서로 다른 방향을 가리킵니다',
      description: '매수/매도 결론보다 무효화 조건, 뉴스 후속 확인, 보유 리스크를 먼저 점검하는 흐름이 좋습니다.',
      rows,
    };
  }

  if (alignedCount > 1) {
    return {
      tone: directionTone(aligned[0]),
      icon: <CheckCircle2 size={16} />,
      label: '합의 형성',
      title: `${directionLabel(aligned[0], '중립')} 쪽으로 신호가 모입니다`,
      description: '기술 신호와 외부 이벤트가 같은 방향이면 실행 조건과 가격 구간을 좁혀 보는 단계입니다.',
      rows,
    };
  }

  return {
    tone: 'neutral' as ConflictTone,
    icon: <CheckCircle2 size={16} />,
    label: '관찰 우위',
    title: '강한 충돌은 없지만 확인 재료가 부족합니다',
    description: '추가 분석이나 최신 리서치를 실행하면 판단 근거가 더 선명해집니다.',
    rows,
  };
}

function recommendationDirection(action?: string | null, nowAction?: string | null): Direction {
  const value = `${action ?? ''} ${nowAction ?? ''}`.toUpperCase();
  if (value.includes('SELL') || value.includes('AVOID')) {
    return -1;
  }
  if (value.includes('BUY')) {
    return 1;
  }
  return 0;
}

function indicatorDirectionCounts(analysis?: AnalysisResponse | null) {
  const result = { positive: 0, negative: 0, neutral: 0 };
  for (const signal of analysis?.indicators ?? []) {
    if (signal.score > 0) {
      result.positive += 1;
    } else if (signal.score < 0) {
      result.negative += 1;
    } else {
      result.neutral += 1;
    }
  }
  return result;
}

function newsDirection(articles: ThemeNewsItem[], events: ChartEvent[]) {
  const articleScores = articles
    .map((article) => article.impactScore)
    .filter((score): score is number => score != null && !Number.isNaN(score));
  const eventScores = events
    .map((event) => event.score)
    .filter((score): score is number => score != null && !Number.isNaN(score));
  const scores = [...articleScores, ...eventScores];
  const positive = scores.filter((score) => score > 0).length;
  const negative = scores.filter((score) => score < 0).length;
  const latest = articles[0]?.title ?? events[0]?.title;
  const direction: Direction = positive > negative ? 1 : negative > positive ? -1 : 0;
  return {
    direction,
    detail:
      scores.length > 0
        ? `호재성 ${positive}건 · 악재성 ${negative}건${latest ? ` · 최근 ${latest}` : ''}`
        : '테마 리서치나 이벤트 캘린더를 갱신하면 외부 재료가 반영됩니다.',
  };
}

function positionRiskDirection(analysis?: AnalysisResponse | null, position?: AssetPosition | null) {
  const insight = analysis?.assetInsight;
  const label = insight?.actionLabel ?? position?.managementSignal ?? '보유 없음';
  const detail =
    insight?.summary ??
    position?.managementSummary ??
    '보유 수량과 리스크 기준을 입력하면 포지션 관점의 반대 신호가 표시됩니다.';
  const value = `${label} ${detail} ${position?.positionStatus ?? ''}`.toUpperCase();
  if (!insight?.hasPosition && !position?.hasPosition) {
    return { direction: 0 as Direction, label, detail, tone: 'neutral' as ConflictTone };
  }
  if (value.includes('SELL') || value.includes('손절') || value.includes('축소') || value.includes('위험')) {
    return { direction: -1 as Direction, label, detail, tone: 'danger' as ConflictTone };
  }
  if (value.includes('BUY') || value.includes('추가') || value.includes('유지') || value.includes('익절')) {
    return { direction: 1 as Direction, label, detail, tone: 'positive' as ConflictTone };
  }
  return { direction: 0 as Direction, label, detail, tone: 'neutral' as ConflictTone };
}

function directionLabel(direction: Direction, neutral: string) {
  if (direction > 0) return '매수 우위';
  if (direction < 0) return '방어 우위';
  return neutral;
}

function directionTone(direction: Direction): ConflictTone {
  if (direction > 0) return 'positive';
  if (direction < 0) return 'danger';
  return 'neutral';
}
