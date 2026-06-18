import { ExternalLink, FileText, Plus, Save, Trash2 } from 'lucide-react';
import { FormEvent, useEffect, useState } from 'react';
import type { InvestmentMemo, InvestmentMemoRequest, StockTarget, ThemeNewsItem } from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  memos: InvestmentMemo[];
  articles: ThemeNewsItem[];
  saving?: boolean;
  onCreate: (payload: InvestmentMemoRequest) => Promise<void>;
  onUpdate: (memoId: number, payload: InvestmentMemoRequest) => Promise<void>;
  onDelete: (memoId: number) => Promise<void>;
  onReview: (memoId: number, includeAi: boolean) => Promise<void>;
}

const emptyDraft: InvestmentMemoRequest = {
  title: '',
  body: '',
  status: 'OPEN',
  dueAt: null,
  sourceUrl: null,
  linkedThemeName: null,
  decisionAction: 'WATCH',
  plannedPrice: null,
  plannedQuantity: null,
};

export function InvestmentMemoPanel({ stock, memos, articles, saving = false, onCreate, onUpdate, onDelete, onReview }: Props) {
  const [draft, setDraft] = useState<InvestmentMemoRequest>(emptyDraft);
  const [editingId, setEditingId] = useState<number | null>(null);

  useEffect(() => {
    setDraft(emptyDraft);
    setEditingId(null);
  }, [stock?.id]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const payload = {
      ...draft,
      title: draft.title.trim(),
      body: draft.body?.trim() || null,
    };
    if (!payload.title) return;
    if (editingId) {
      await onUpdate(editingId, payload);
    } else {
      await onCreate(payload);
    }
    setDraft(emptyDraft);
    setEditingId(null);
  };

  const useArticle = (article: ThemeNewsItem) => {
    setDraft({
      title: article.impactLabel ? `${article.impactLabel}: ${article.title}` : article.title,
      body: article.impactReason || article.snippet || '',
      status: 'WATCH',
      dueAt: null,
      sourceUrl: article.url ?? null,
      linkedThemeName: article.themeName ?? null,
      decisionAction: 'WATCH',
      plannedPrice: null,
      plannedQuantity: null,
    });
    setEditingId(null);
  };

  const edit = (memo: InvestmentMemo) => {
    setEditingId(memo.id);
    setDraft({
      title: memo.title,
      body: memo.body ?? '',
      status: memo.status,
      dueAt: memo.dueAt ?? null,
      sourceUrl: memo.sourceUrl ?? null,
      linkedThemeName: memo.linkedThemeName ?? null,
      decisionAction: memo.decisionAction ?? 'WATCH',
      plannedPrice: memo.plannedPrice ?? null,
      plannedQuantity: memo.plannedQuantity ?? null,
    });
  };

  return (
    <section className="panel memo-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Decision Journal</p>
          <h2>투자 메모</h2>
        </div>
        <FileText size={18} />
      </div>

      {stock ? (
        <>
          <form className="memo-form" onSubmit={submit}>
            <div className="memo-form-grid">
              <input
                value={draft.title}
                onChange={(event) => setDraft((current) => ({ ...current, title: event.target.value }))}
                placeholder="판단 제목"
                required
              />
              <select value={draft.status ?? 'OPEN'} onChange={(event) => setDraft((current) => ({ ...current, status: event.target.value }))}>
                <option value="OPEN">진행</option>
                <option value="WATCH">관찰</option>
                <option value="DONE">완료</option>
                <option value="ARCHIVED">보관</option>
              </select>
              <select value={draft.decisionAction ?? 'WATCH'} onChange={(event) => setDraft((current) => ({ ...current, decisionAction: event.target.value }))}>
                <option value="WATCH">관찰</option>
                <option value="BUY">매수</option>
                <option value="ADD">추가매수</option>
                <option value="HOLD">보유</option>
                <option value="TRIM">비중축소</option>
                <option value="SELL">매도</option>
              </select>
              <input
                type="datetime-local"
                value={toLocalInputValue(draft.dueAt)}
                onChange={(event) => setDraft((current) => ({ ...current, dueAt: event.target.value ? new Date(event.target.value).toISOString() : null }))}
              />
            </div>
            <textarea
              rows={3}
              value={draft.body ?? ''}
              onChange={(event) => setDraft((current) => ({ ...current, body: event.target.value }))}
              placeholder="매수 이유, 무효화 조건, 다음 확인 포인트"
            />
            <div className="memo-form-grid">
              <input
                value={draft.sourceUrl ?? ''}
                onChange={(event) => setDraft((current) => ({ ...current, sourceUrl: event.target.value || null }))}
                placeholder="관련 기사 URL"
              />
              <input
                value={draft.linkedThemeName ?? ''}
                onChange={(event) => setDraft((current) => ({ ...current, linkedThemeName: event.target.value || null }))}
                placeholder="연결 테마"
              />
              <input
                type="number"
                step="any"
                value={draft.plannedPrice ?? ''}
                onChange={(event) => setDraft((current) => ({ ...current, plannedPrice: event.target.value ? Number(event.target.value) : null }))}
                placeholder="결정 기준가"
              />
              <input
                type="number"
                step="any"
                value={draft.plannedQuantity ?? ''}
                onChange={(event) => setDraft((current) => ({ ...current, plannedQuantity: event.target.value ? Number(event.target.value) : null }))}
                placeholder="계획 수량"
              />
            </div>
            <div className="memo-form-actions">
              <Button type="submit" disabled={saving || !draft.title.trim()}>
                {editingId ? <Save size={15} /> : <Plus size={15} />}
                {editingId ? '메모 저장' : '메모 추가'}
              </Button>
            </div>
          </form>

          {articles.length > 0 && (
            <div className="memo-article-picks">
              {articles.slice(0, 3).map((article) => (
                <button type="button" key={`${article.url}-${article.title}`} onClick={() => useArticle(article)}>
                  <span>{article.impactLabel || '기사'}</span>
                  <strong>{article.title}</strong>
                </button>
              ))}
            </div>
          )}

          <div className="memo-list">
            {memos.length > 0 ? (
              memos.map((memo) => (
                <div className="memo-row" key={memo.id}>
                  <div>
                    <span>{statusLabel(memo.status)}{memo.linkedThemeName ? ` · ${memo.linkedThemeName}` : ''}</span>
                    <strong>{memo.title}</strong>
                    {memo.body && <p>{memo.body}</p>}
                    {(memo.decisionAction || memo.plannedPrice || memo.outcomePercent != null) && (
                      <small>
                        {decisionLabel(memo.decisionAction)} · 기준 {formatNumber(memo.plannedPrice)} · 결과 {formatSignedPercent(memo.outcomePercent)}
                      </small>
                    )}
                    {memo.reviewSummary && <p className="memo-review">{memo.reviewSummary}</p>}
                    {memo.dueAt && <small>확인일 {formatDate(memo.dueAt)}</small>}
                  </div>
                  <div className="memo-actions">
                    {memo.sourceUrl && (
                      <a href={memo.sourceUrl} target="_blank" rel="noreferrer" aria-label="관련 기사 열기">
                        <ExternalLink size={15} />
                      </a>
                    )}
                    <Button type="button" variant="secondary" size="sm" onClick={() => edit(memo)}>
                      수정
                    </Button>
                    <Button type="button" variant="secondary" size="sm" disabled={saving} onClick={() => onReview(memo.id, true)}>
                      복기
                    </Button>
                    <Button type="button" variant="danger" size="sm" onClick={() => onDelete(memo.id)}>
                      <Trash2 size={14} />
                    </Button>
                  </div>
                </div>
              ))
            ) : (
              <div className="empty-state compact">
                <p>아직 저장된 투자 메모가 없습니다.</p>
              </div>
            )}
          </div>
        </>
      ) : (
        <div className="empty-state compact">
          <p>종목을 선택하세요.</p>
        </div>
      )}
    </section>
  );
}

function decisionLabel(action?: string | null) {
  switch (action) {
    case 'BUY':
      return '매수';
    case 'ADD':
      return '추가매수';
    case 'HOLD':
      return '보유';
    case 'TRIM':
      return '비중축소';
    case 'SELL':
      return '매도';
    default:
      return '관찰';
  }
}

function statusLabel(status: string) {
  switch (status) {
    case 'WATCH':
      return '관찰';
    case 'DONE':
      return '완료';
    case 'ARCHIVED':
      return '보관';
    default:
      return '진행';
  }
}

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: Math.abs(value) >= 1000 ? 0 : 4 });
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}

function toLocalInputValue(value?: string | null) {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

function formatDate(value?: string | null) {
  if (!value) return '-';
  return new Date(value).toLocaleString(undefined, {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}
