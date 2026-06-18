import { Check, Plus, Save, Trash2 } from 'lucide-react';
import { FormEvent, useEffect, useState } from 'react';
import { CHART_INTERVALS, CHART_RANGES, DEFAULT_CHART_INTERVAL, DEFAULT_CHART_RANGE } from '../lib/chartOptions';
import type { StockTarget, StockTargetRequest } from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  compact?: boolean;
  onSubmit: (payload: StockTargetRequest) => Promise<void>;
  onDelete?: () => Promise<void>;
}

const emptyForm: StockTargetRequest = {
  symbol: '',
  name: '',
  exchangeName: '',
  currency: '',
  active: true,
  refreshIntervalSeconds: 60,
  chartRange: DEFAULT_CHART_RANGE,
  chartInterval: DEFAULT_CHART_INTERVAL,
  note: '',
};

export function StockForm({ stock, compact = false, onSubmit, onDelete }: Props) {
  const [form, setForm] = useState<StockTargetRequest>(emptyForm);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!stock) {
      setForm(emptyForm);
      return;
    }
    setForm({
      symbol: stock.symbol,
      name: stock.name ?? '',
      exchangeName: stock.exchangeName ?? '',
      currency: stock.currency ?? '',
      active: stock.active,
      refreshIntervalSeconds: stock.refreshIntervalSeconds,
      chartRange: stock.chartRange,
      chartInterval: stock.chartInterval,
      note: stock.note ?? '',
    });
  }, [stock]);

  const setField = <K extends keyof StockTargetRequest>(key: K, value: StockTargetRequest[K]) => {
    setForm((current) => ({ ...current, [key]: value }));
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setSubmitting(true);
    try {
      await onSubmit({
        ...form,
        symbol: form.symbol.trim(),
        refreshIntervalSeconds: Number(form.refreshIntervalSeconds ?? 60),
      });
      if (!stock) {
        setForm(emptyForm);
      }
    } catch {
      // The parent surface owns user-facing error banners. Keep the draft intact.
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form className={compact ? 'stock-form compact' : 'stock-form'} onSubmit={submit}>
      <div className="form-grid">
        <label>
          <span>심볼</span>
          <input
            value={form.symbol}
            onChange={(event) => setField('symbol', event.target.value)}
            placeholder="AAPL, NVDA, 005380"
            required
          />
          {!stock && <small className="field-hint">한국 6자리 코드는 .KS/.KQ를 자동 확인합니다.</small>}
        </label>
        <label>
          <span>표시 이름</span>
          <input value={form.name ?? ''} onChange={(event) => setField('name', event.target.value)} />
        </label>
        {!compact && (
          <>
            <label>
              <span>거래소</span>
              <input value={form.exchangeName ?? ''} onChange={(event) => setField('exchangeName', event.target.value)} />
            </label>
            <label>
              <span>통화</span>
              <input value={form.currency ?? ''} onChange={(event) => setField('currency', event.target.value)} />
            </label>
          </>
        )}
        <label>
          <span>갱신 주기(초)</span>
          <input
            type="number"
            min={10}
            max={86400}
            value={form.refreshIntervalSeconds ?? 60}
            onChange={(event) => setField('refreshIntervalSeconds', Number(event.target.value))}
          />
        </label>
        <label>
          <span>차트 범위</span>
          <select value={form.chartRange} onChange={(event) => setField('chartRange', event.target.value)}>
            {CHART_RANGES.map((range) => (
              <option key={range.value} value={range.value}>
                {range.label}
              </option>
            ))}
          </select>
        </label>
        <label>
          <span>간격</span>
          <select value={form.chartInterval} onChange={(event) => setField('chartInterval', event.target.value)}>
            {CHART_INTERVALS.map((interval) => (
              <option key={interval.value} value={interval.value}>
                {interval.label}
              </option>
            ))}
          </select>
        </label>
        <label className="check-row">
          <input
            type="checkbox"
            checked={Boolean(form.active)}
            onChange={(event) => setField('active', event.target.checked)}
          />
          <span>실시간 분석</span>
        </label>
      </div>
      {!compact && (
        <label>
          <span>메모</span>
          <textarea value={form.note ?? ''} onChange={(event) => setField('note', event.target.value)} rows={3} />
        </label>
      )}
      <div className="button-row">
        <Button type="submit" disabled={submitting}>
          {stock ? <Save size={16} /> : <Plus size={16} />}
          {stock ? '저장' : '추가'}
        </Button>
        {stock?.active && (
          <span className="state-pill">
            <Check size={14} />
            활성
          </span>
        )}
        {stock && onDelete && (
          <Button type="button" variant="danger" onClick={onDelete}>
            <Trash2 size={16} />
            삭제
          </Button>
        )}
      </div>
    </form>
  );
}
