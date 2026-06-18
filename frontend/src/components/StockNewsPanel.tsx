import { ExternalLink, Newspaper } from 'lucide-react';
import type { StockTarget, ThemeNewsItem } from '../types/api';
import { MarkdownText } from './MarkdownText';

interface Props {
  stock?: StockTarget | null;
  articles: ThemeNewsItem[];
}

export function StockNewsPanel({ stock, articles }: Props) {
  return (
    <section className="panel stock-news-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Theme Signals</p>
          <h2>관련 테마 기사</h2>
        </div>
        <Newspaper size={18} />
      </div>

      {stock && articles.length > 0 ? (
        <div className="stock-news-list">
          {articles.slice(0, 12).map((article) => (
            <a className="stock-news-row" href={article.url ?? '#'} target="_blank" rel="noreferrer" key={`${article.url}-${article.title}`}>
              <div className="stock-news-row-head">
                <span>{article.themeName || '테마'}</span>
                <ImpactBadge label={article.impactLabel} score={article.impactScore} reason={article.impactReason} />
              </div>
              <strong>{article.title}</strong>
              <small>
                {article.source || '출처 미상'} · {formatDate(article.publishedAt)}
              </small>
              <div className="news-quality-row">
                <b>신뢰도 {article.sourceTrustLabel || '미확인'} {formatTrust(article.sourceTrustScore)}</b>
                {Number(article.clusterSize ?? 0) > 1 && <b>이슈 {article.clusterSize}건</b>}
                {article.duplicate && <b>중복</b>}
              </div>
              {article.impactReason && (
                <div className="stock-news-reason">
                  <MarkdownText value={article.impactReason} compact />
                </div>
              )}
              {article.snippet && (
                <div className="stock-news-snippet">
                  <MarkdownText value={article.snippet} compact />
                </div>
              )}
              <ExternalLink className="stock-news-link-icon" size={14} />
            </a>
          ))}
        </div>
      ) : (
        <div className="empty-state compact">
          <p>{stock ? '아직 이 종목과 연결된 테마 기사가 없습니다.' : '종목을 선택하세요.'}</p>
        </div>
      )}
    </section>
  );
}

function ImpactBadge({ label, score, reason }: { label?: string | null; score?: number | null; reason?: string | null }) {
  if (isPendingImpact(label, score, reason)) {
    return <b className="impact-badge pending">분석 대기</b>;
  }
  const resolvedLabel = label || impactLabel(score);
  return (
    <b className={`impact-badge ${impactClass(score, resolvedLabel)}`}>
      {resolvedLabel} {formatImpactScore(score)}
    </b>
  );
}

function formatDate(value?: string | null) {
  if (!value) {
    return '-';
  }
  return new Date(value).toLocaleString(undefined, {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function formatImpactScore(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '0.00';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}`;
}

function formatTrust(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '';
  }
  return `${Math.round(value * 100)}%`;
}

function impactLabel(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '중립';
  }
  if (value > 0.15) {
    return '호재';
  }
  if (value < -0.15) {
    return '악재';
  }
  return '중립';
}

function impactClass(score?: number | null, label?: string | null) {
  if (label === '호재' || Number(score ?? 0) > 0.15) {
    return 'positive';
  }
  if (label === '악재' || Number(score ?? 0) < -0.15) {
    return 'danger';
  }
  return 'neutral';
}

function isPendingImpact(label?: string | null, score?: number | null, reason?: string | null) {
  return (
    label == null ||
    score == null ||
    reason?.includes('AI 기사 영향 분석이 없어서')
  );
}
