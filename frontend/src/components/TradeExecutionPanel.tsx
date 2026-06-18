import { Banknote, History, Plus, RefreshCw, Trash2 } from 'lucide-react';
import { FormEvent, useEffect, useMemo, useState } from 'react';
import type { StockTarget, TradeExecution, TradeExecutionRequest } from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  trades: TradeExecution[];
  currentPrice?: number | null;
  saving?: boolean;
  onCreate: (payload: TradeExecutionRequest) => Promise<void>;
  onDelete: (tradeId: number) => Promise<void>;
}

type TradeAction = 'BUY' | 'SELL';

interface Draft {
  action: TradeAction;
  quantity: string;
  price: string;
  feeAmount: string;
  slippageAmount: string;
  sourceType: string;
  note: string;
  executedAt: string;
}

const emptyDraft: Draft = {
  action: 'BUY',
  quantity: '',
  price: '',
  feeAmount: '',
  slippageAmount: '',
  sourceType: 'MANUAL',
  note: '',
  executedAt: '',
};

export function TradeExecutionPanel({ stock, trades, currentPrice, saving = false, onCreate, onDelete }: Props) {
  const [draft, setDraft] = useState<Draft>(emptyDraft);
  const defaultPrice = useMemo(() => currentPrice ?? stock?.lastPrice ?? null, [currentPrice, stock?.lastPrice]);

  useEffect(() => {
    setDraft({
      ...emptyDraft,
      price: defaultPrice == null ? '' : String(roundInput(defaultPrice)),
    });
  }, [stock?.id, defaultPrice]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const quantity = Number(draft.quantity);
    const price = Number(draft.price);
    if (!stock || !Number.isFinite(quantity) || quantity <= 0 || !Number.isFinite(price) || price <= 0) {
      return;
    }
    await onCreate({
      action: draft.action,
      quantity,
      price,
      feeAmount: nullableNumber(draft.feeAmount),
      slippageAmount: nullableNumber(draft.slippageAmount),
      sourceType: draft.sourceType || 'MANUAL',
      note: draft.note.trim() || null,
      executedAt: draft.executedAt ? new Date(draft.executedAt).toISOString() : null,
    });
    setDraft({
      ...emptyDraft,
      action: draft.action,
      price: defaultPrice == null ? '' : String(roundInput(defaultPrice)),
    });
  };

  return (
    <section className="panel trade-log-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Execution Journal</p>
          <h2>거래 실행 로그</h2>
        </div>
        <History size={18} />
      </div>

      {stock ? (
        <>
          <form className="trade-log-form" onSubmit={submit}>
            <div className="trade-log-grid">
              <label>
                <span>액션</span>
                <select value={draft.action} onChange={(event) => setDraft({ ...draft, action: event.target.value as TradeAction })}>
                  <option value="BUY">매수</option>
                  <option value="SELL">매도</option>
                </select>
              </label>
              <label>
                <span>수량</span>
                <input
                  type="number"
                  min={0}
                  step="any"
                  value={draft.quantity}
                  onChange={(event) => setDraft({ ...draft, quantity: event.target.value })}
                  required
                />
              </label>
              <label>
                <span>체결가</span>
                <input
                  type="number"
                  min={0}
                  step="any"
                  value={draft.price}
                  onChange={(event) => setDraft({ ...draft, price: event.target.value })}
                  required
                />
              </label>
              <label>
                <span>수수료</span>
                <input type="number" min={0} step="any" value={draft.feeAmount} onChange={(event) => setDraft({ ...draft, feeAmount: event.target.value })} />
              </label>
              <label>
                <span>슬리피지</span>
                <input type="number" min={0} step="any" value={draft.slippageAmount} onChange={(event) => setDraft({ ...draft, slippageAmount: event.target.value })} />
              </label>
              <label className="trade-time-field">
                <span>체결 시각</span>
                <input type="datetime-local" value={draft.executedAt} onChange={(event) => setDraft({ ...draft, executedAt: event.target.value })} />
              </label>
            </div>
            <div className="trade-log-grid secondary">
              <label>
                <span>출처</span>
                <select value={draft.sourceType} onChange={(event) => setDraft({ ...draft, sourceType: event.target.value })}>
                  <option value="MANUAL">직접 입력</option>
                  <option value="ALERT">알림</option>
                  <option value="MEMO">투자 메모</option>
                  <option value="REBALANCE">리밸런싱</option>
                </select>
              </label>
              <label className="trade-note-field">
                <span>실행 메모</span>
                <input value={draft.note} onChange={(event) => setDraft({ ...draft, note: event.target.value })} placeholder="체결 이유, 주문 유형, 사후 확인 포인트" />
              </label>
              <Button className="trade-log-submit" type="submit" disabled={saving || !draft.quantity || !draft.price}>
                {saving ? <RefreshCw className="spin" size={15} /> : <Plus size={15} />}
                거래 기록
              </Button>
            </div>
          </form>

          <div className="trade-log-list">
            {trades.length > 0 ? (
              trades.slice(0, 8).map((trade) => (
                <div className={`trade-log-row ${trade.action.toLowerCase()}`} key={trade.id}>
                  <div className="trade-log-action">
                    <Banknote size={15} />
                    <strong>{trade.action === 'SELL' ? '매도' : '매수'}</strong>
                    <span>{formatDate(trade.executedAt)}</span>
                  </div>
                  <div>
                    <span>{formatQuantity(trade.quantity)}주 · {formatMoney(trade.price, stock.currency)}</span>
                    <strong>{formatMoney(trade.netAmount, stock.currency)}</strong>
                  </div>
                  <div>
                    <span>실현손익</span>
                    <strong className={Number(trade.realizedProfitAmount ?? 0) < 0 ? 'down' : 'up'}>
                      {formatSignedMoney(trade.realizedProfitAmount, stock.currency)}
                    </strong>
                    <small>{formatSignedPercent(trade.realizedProfitPercent)}</small>
                  </div>
                  <Button type="button" variant="danger" size="sm" disabled={saving} onClick={() => onDelete(trade.id)}>
                    <Trash2 size={14} />
                  </Button>
                  {trade.note && <p>{trade.note}</p>}
                </div>
              ))
            ) : (
              <div className="empty-state compact">
                <p>아직 기록된 실제 거래가 없습니다.</p>
              </div>
            )}
          </div>
        </>
      ) : (
        <div className="empty-state compact">
          <p>종목을 선택하면 거래 실행 로그를 기록할 수 있습니다.</p>
        </div>
      )}
    </section>
  );
}

function nullableNumber(value: string) {
  if (!value.trim()) return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

function roundInput(value: number) {
  return Math.round(value * 10000) / 10000;
}

function formatDate(value?: string | null) {
  if (!value) return '-';
  return new Date(value).toLocaleString(undefined, { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' });
}

function formatQuantity(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: 6 });
}

function formatMoney(value?: number | null, currency?: string | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const maximumFractionDigits = currency === 'KRW' || Math.abs(value) >= 1000 ? 0 : 2;
  return `${currency ? `${currency} ` : ''}${value.toLocaleString(undefined, { maximumFractionDigits })}`;
}

function formatSignedMoney(value?: number | null, currency?: string | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : value < 0 ? '-' : '';
  return `${sign}${formatMoney(Math.abs(value), currency)}`;
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}
