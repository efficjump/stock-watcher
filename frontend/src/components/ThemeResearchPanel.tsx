import {
  Bot,
  CalendarClock,
  CheckCircle2,
  ExternalLink,
  ListPlus,
  Newspaper,
  Plus,
  RefreshCw,
  Save,
  Search,
  ShieldAlert,
  Sparkles,
  Trash2,
  TrendingUp,
  X,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { normalizeSymbol, symbolDisplayName, type SymbolDisplayLookup } from '../lib/display';
import type { ThemeResearchRun, ThemeStockRecommendation, ThemeWatch, ThemeWatchRequest } from '../types/api';
import { MarkdownText } from './MarkdownText';
import { Button } from './ui/button';

interface Props {
  themes: ThemeWatch[];
  selectedId?: number | null;
  runs: ThemeResearchRun[];
  loading: boolean;
  running: boolean;
  runMode?: 'collect' | 'ai' | null;
  saving: boolean;
  registeredSymbols?: string[];
  symbolDisplayLookup?: SymbolDisplayLookup;
  addingCandidateSymbol?: string | null;
  onSelect: (id: number) => void;
  onCreate: (payload: ThemeWatchRequest) => Promise<void>;
  onUpdate: (id: number, payload: ThemeWatchRequest) => Promise<void>;
  onDelete: (id: number) => Promise<void>;
  onAnalyze: (id: number, includeAi: boolean) => Promise<void>;
  onAddCandidate?: (candidate: ThemeStockRecommendation) => Promise<void>;
}

export function ThemeResearchPanel({
  themes,
  selectedId,
  runs,
  loading,
  running,
  runMode,
  saving,
  registeredSymbols = [],
  symbolDisplayLookup,
  addingCandidateSymbol,
  onSelect,
  onCreate,
  onUpdate,
  onDelete,
  onAnalyze,
  onAddCandidate,
}: Props) {
  const [showAddForm, setShowAddForm] = useState(false);
  const selectedTheme = useMemo(() => themes.find((theme) => theme.id === selectedId) ?? null, [themes, selectedId]);
  const latestRun = runs[0] ?? null;
  const collectBusy = running && runMode !== 'ai';
  const aiBusy = running && runMode === 'ai';

  useEffect(() => {
    setShowAddForm(themes.length === 0);
  }, [themes.length]);

  const remove = async () => {
    if (!selectedTheme) return;
    await onDelete(selectedTheme.id);
  };

  return (
    <div className="theme-layout">
      <section className="panel theme-list-panel">
        <div className="panel-heading">
          <div>
            <p className="eyebrow">Theme Research</p>
            <h2>테마</h2>
          </div>
          <div className="button-row">
            {loading && <RefreshCw className="spin" size={18} />}
            <Button type="button" variant="secondary" size="icon" onClick={() => setShowAddForm((current) => !current)}>
              {showAddForm ? <X size={16} /> : <Plus size={16} />}
            </Button>
          </div>
        </div>

        {showAddForm && (
          <ThemeForm
            compact
            busy={saving}
            submitLabel="추가"
            onSubmit={async (payload) => {
              await onCreate(payload);
              setShowAddForm(false);
            }}
          />
        )}

        <div className="theme-list">
          {themes.map((theme) => (
            <button
              key={theme.id}
              type="button"
              className={theme.id === selectedId ? 'theme-row selected' : 'theme-row'}
              onClick={() => onSelect(theme.id)}
            >
              <div>
                <strong>{theme.name}</strong>
                <span>{theme.query}</span>
              </div>
              <div className="theme-row-meta">
                <b>{theme.lastRecommendationCount ?? 0}</b>
                <span>{theme.enabled ? `${theme.refreshIntervalSeconds}초` : '중지'}</span>
              </div>
            </button>
          ))}
        </div>

        {themes.length === 0 && (
          <div className="empty-state">
            <Newspaper size={24} />
            <p>테마를 추가하세요.</p>
          </div>
        )}
      </section>

      <section className="panel theme-detail-panel">
        <div className="panel-heading">
          <div>
            <p className="eyebrow">Live Theme Monitor</p>
            <h2>{selectedTheme ? selectedTheme.name : '테마 미선택'}</h2>
          </div>
          <div className="button-row">
            <Button type="button" variant="secondary" disabled={!selectedTheme || running} onClick={() => selectedTheme && onAnalyze(selectedTheme.id, false)}>
              {collectBusy ? <RefreshCw className="spin" size={16} /> : <Search size={16} />}
              {collectBusy ? '수집 중' : '수집'}
            </Button>
            <Button type="button" disabled={!selectedTheme || running} onClick={() => selectedTheme && onAnalyze(selectedTheme.id, true)}>
              {aiBusy ? <RefreshCw className="spin" size={16} /> : <Bot size={16} />}
              {aiBusy ? 'AI 분석 중' : 'AI 분석'}
            </Button>
          </div>
        </div>

        {selectedTheme ? (
          <>
            <ThemeForm
              theme={selectedTheme}
              busy={saving}
              submitLabel="저장"
              onSubmit={(payload) => onUpdate(selectedTheme.id, payload)}
              onDelete={remove}
            />

            <ThemeRunSummary
              theme={selectedTheme}
              run={latestRun}
              running={running}
              registeredSymbols={registeredSymbols}
              symbolDisplayLookup={symbolDisplayLookup}
              addingCandidateSymbol={addingCandidateSymbol}
              onAddCandidate={onAddCandidate}
            />
          </>
        ) : (
          <div className="empty-state">
            <Sparkles size={26} />
            <p>왼쪽에서 테마를 선택하거나 추가하세요.</p>
          </div>
        )}
      </section>
    </div>
  );
}

function ThemeForm({
  theme,
  compact,
  busy,
  submitLabel,
  onSubmit,
  onDelete,
}: {
  theme?: ThemeWatch | null;
  compact?: boolean;
  busy: boolean;
  submitLabel: string;
  onSubmit: (payload: ThemeWatchRequest) => Promise<void>;
  onDelete?: () => Promise<void>;
}) {
  const [draft, setDraft] = useState({
    name: '',
    query: '',
    refreshIntervalSeconds: 900,
    maxRecommendations: 10,
    enabled: true,
  });

  useEffect(() => {
    setDraft({
      name: theme?.name ?? '',
      query: theme?.query ?? '',
      refreshIntervalSeconds: theme?.refreshIntervalSeconds ?? 900,
      maxRecommendations: theme?.maxRecommendations ?? 10,
      enabled: theme?.enabled ?? true,
    });
  }, [theme?.id]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await onSubmit({
      name: draft.name.trim(),
      query: draft.query.trim(),
      enabled: draft.enabled,
      refreshIntervalSeconds: Number(draft.refreshIntervalSeconds),
      maxRecommendations: Number(draft.maxRecommendations),
    });
  };

  return (
    <form className={compact ? 'theme-form compact' : 'theme-form'} onSubmit={submit}>
      <div className="theme-form-grid">
        <label>
          테마명
          <input value={draft.name} onChange={(event) => setDraft((current) => ({ ...current, name: event.target.value }))} placeholder="예: AI 반도체" required />
        </label>
        <label>
          검색어
          <input value={draft.query} onChange={(event) => setDraft((current) => ({ ...current, query: event.target.value }))} placeholder="테마명과 다르게 수집할 키워드" />
        </label>
        <label>
          주기(초)
          <input
            type="number"
            min={60}
            max={86400}
            value={draft.refreshIntervalSeconds}
            onChange={(event) => setDraft((current) => ({ ...current, refreshIntervalSeconds: Number(event.target.value) }))}
          />
        </label>
        <label>
          추천 수
          <input
            type="number"
            min={1}
            max={30}
            value={draft.maxRecommendations}
            onChange={(event) => setDraft((current) => ({ ...current, maxRecommendations: Number(event.target.value) }))}
          />
        </label>
      </div>

      <div className="theme-form-actions">
        <label className="switch-row">
          <input
            type="checkbox"
            checked={draft.enabled}
            onChange={(event) => setDraft((current) => ({ ...current, enabled: event.target.checked }))}
          />
          자동 수집
        </label>
        <div className="button-row">
          {onDelete && (
            <Button type="button" variant="danger" disabled={busy} onClick={onDelete}>
              <Trash2 size={15} />
              삭제
            </Button>
          )}
          <Button type="submit" variant="secondary" disabled={busy || !draft.name.trim()}>
            <Save size={15} />
            {submitLabel}
          </Button>
        </div>
      </div>
    </form>
  );
}

function ThemeRunSummary({
  theme,
  run,
  running,
  registeredSymbols,
  symbolDisplayLookup,
  addingCandidateSymbol,
  onAddCandidate,
}: {
  theme: ThemeWatch;
  run?: ThemeResearchRun | null;
  running: boolean;
  registeredSymbols: string[];
  symbolDisplayLookup?: SymbolDisplayLookup;
  addingCandidateSymbol?: string | null;
  onAddCandidate?: (candidate: ThemeStockRecommendation) => Promise<void>;
}) {
  const summary = run?.summary ?? theme.lastSummary;
  const recommendations = run?.recommendations ?? [];
  const articles = run?.articles ?? [];
  const keyDrivers = run?.keyDrivers ?? [];
  const risks = run?.risks ?? [];
  const registeredSymbolKeys = useMemo(
    () => new Set(registeredSymbols.map(normalizeSymbol)),
    [registeredSymbols],
  );

  if (!run && !summary) {
    return (
      <div className="theme-run-empty">
        <CalendarClock size={22} />
        <p>{running ? '테마 콘텐츠를 수집하고 있습니다.' : '수집을 실행하면 최신 뉴스와 후보 신호가 표시됩니다.'}</p>
      </div>
    );
  }

  return (
    <div className="theme-run">
      <div className="theme-run-head">
        <div>
          <p className="eyebrow">Latest Run</p>
          <h3>{formatDate(run?.createdAt ?? theme.lastCollectedAt)}</h3>
        </div>
        <div className="theme-score-grid">
          <ScoreTile label="심리" value={formatScore(run?.sentimentScore ?? theme.lastSentimentScore, true)} />
          <ScoreTile label="기회" value={formatScore(run?.opportunityScore ?? theme.lastOpportunityScore)} />
          <ScoreTile label="기사" value={`${articles.length}`} />
          <ScoreTile label="추천" value={`${recommendations.length || theme.lastRecommendationCount || 0}`} />
        </div>
      </div>

      {summary && (
        <div className="theme-summary">
          <MarkdownText value={summary} compact />
        </div>
      )}

      {(keyDrivers.length > 0 || risks.length > 0) && (
        <div className="theme-brief-grid">
          <BriefList icon={<TrendingUp size={16} />} title="동인" items={keyDrivers} />
          <BriefList icon={<ShieldAlert size={16} />} title="리스크" items={risks} />
        </div>
      )}

      <div className="theme-section-head">
        <div>
          <p className="eyebrow">Top Signals</p>
          <h3>추천 후보</h3>
        </div>
      </div>

      {recommendations.length > 0 ? (
        <div className="theme-recommendation-list">
          {recommendations.map((item) => {
            const registered = item.registered || registeredSymbolKeys.has(normalizeSymbol(item.symbol));
            const adding = addingCandidateSymbol != null && normalizeSymbol(addingCandidateSymbol) === normalizeSymbol(item.symbol);
            return (
              <div className="theme-recommendation-row" key={`${item.symbol}-${registered ? 'registered' : 'candidate'}`}>
                <div className="theme-rec-main">
                  <span className={`level level-${item.recommendationLevel ?? 3}`}>{item.recommendationLevel ?? '-'}</span>
                  <div>
                    <strong>{item.name || symbolDisplayName(item.symbol, symbolDisplayLookup, '종목명 미확인')}</strong>
                    <span>{registered ? '관심종목 등록됨' : '추천 후보'}</span>
                  </div>
                </div>
                <div className="theme-rec-metrics">
                  <Metric label="판단" value={actionLabel(item.recommendationAction)} />
                  <Metric label="현재가" value={formatNumber(item.price)} />
                  <Metric label="변동률" value={formatPercent(item.changePercent)} tone={Number(item.changePercent ?? 0) < 0 ? 'danger' : 'positive'} />
                  <Metric label="테마" value={formatScore(item.themeRelevanceScore)} />
                </div>
                <div className="theme-rec-note">
                  <div className="theme-rec-note-head">
                    {registered ? (
                      <b className="registered">
                        <CheckCircle2 size={14} />
                        등록됨
                      </b>
                    ) : (
                      <>
                        <b className="candidate">미등록</b>
                        <Button
                          type="button"
                          variant="secondary"
                          size="sm"
                          disabled={adding || !item.symbol?.trim() || !onAddCandidate}
                          onClick={() => onAddCandidate?.(item)}
                        >
                          {adding ? <RefreshCw className="spin" size={14} /> : <ListPlus size={14} />}
                          {adding ? '추가 중' : '종목 추가'}
                        </Button>
                      </>
                    )}
                  </div>
                  <div className="theme-rec-reason">
                    <MarkdownText value={item.reason || item.catalyst || '검증된 후보입니다.'} compact />
                  </div>
                  {item.topSignals.length > 0 && <span>{item.topSignals.join(' · ')}</span>}
                </div>
              </div>
            );
          })}
        </div>
      ) : (
        <div className="empty-state compact">
          <p>검증된 추천 후보가 아직 없습니다.</p>
        </div>
      )}

      <div className="theme-section-head">
        <div>
          <p className="eyebrow">Collected Content</p>
          <h3>수집 기사</h3>
        </div>
      </div>

      {articles.length > 0 ? (
        <div className="theme-article-list">
          {articles.slice(0, 18).map((article) => (
            <a className="theme-article-row" href={article.url ?? '#'} target="_blank" rel="noreferrer" key={`${article.url}-${article.title}`}>
              <div>
                <div className="theme-article-title-row">
                  <strong>{article.title}</strong>
                  <ImpactBadge label={article.impactLabel} score={article.impactScore} reason={article.impactReason} />
                </div>
                <span>
                  {article.source || '출처 미상'} · {formatDate(article.publishedAt)}
                  {article.matchedSymbol ? ` · ${symbolDisplayName(article.matchedSymbol, symbolDisplayLookup)}` : ''}
                </span>
                <div className="news-quality-row">
                  <b>신뢰도 {article.sourceTrustLabel || '미확인'} {formatTrust(article.sourceTrustScore)}</b>
                  {Number(article.clusterSize ?? 0) > 1 && <b>이슈 {article.clusterSize}건</b>}
                  {article.duplicate && <b>중복</b>}
                </div>
                {article.impactReason && (
                  <div className="theme-article-reason">
                    <MarkdownText value={article.impactReason} compact />
                  </div>
                )}
                {article.snippet && (
                  <div className="theme-article-snippet">
                    <MarkdownText value={article.snippet} compact />
                  </div>
                )}
              </div>
              <ExternalLink size={15} />
            </a>
          ))}
        </div>
      ) : (
        <div className="empty-state compact">
          <p>수집된 기사가 없습니다.</p>
        </div>
      )}
    </div>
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

function BriefList({ icon, title, items }: { icon: ReactNode; title: string; items: string[] }) {
  if (!items.length) {
    return null;
  }
  return (
    <div className="theme-brief-list">
      <div>
        {icon}
        <strong>{title}</strong>
      </div>
      <ul>
        {items.slice(0, 5).map((item) => (
          <li key={item}>
            <MarkdownText value={item} compact />
          </li>
        ))}
      </ul>
    </div>
  );
}

function ScoreTile({ label, value }: { label: string; value: string }) {
  return (
    <div className="theme-score-tile">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function Metric({ label, value, tone }: { label: string; value: string; tone?: 'danger' | 'positive' }) {
  return (
    <div className={`theme-rec-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function actionLabel(action?: string | null) {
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
  const absolute = Math.abs(value);
  const maximumFractionDigits = absolute >= 1000 ? 0 : absolute >= 100 ? 2 : absolute >= 1 ? 3 : 4;
  return value.toLocaleString(undefined, { maximumFractionDigits });
}

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}

function formatScore(value?: number | null, signed = false) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const normalized = signed ? value : value * 100;
  const sign = signed && normalized > 0 ? '+' : '';
  return signed
    ? `${sign}${normalized.toLocaleString(undefined, { maximumFractionDigits: 2 })}`
    : `${normalized.toLocaleString(undefined, { maximumFractionDigits: 0 })}%`;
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
