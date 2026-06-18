import { AlertTriangle, Banknote, Save, ShieldCheck, WalletCards, X } from 'lucide-react';
import { FormEvent, useEffect, useMemo, useState } from 'react';
import type { AssetPosition, AssetPositionRequest, StockTarget } from '../types/api';
import { Badge } from './ui/badge';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  position?: AssetPosition | null;
  saving?: boolean;
  editable?: boolean;
  onSave?: (payload: AssetPositionRequest) => Promise<void>;
  onDelete?: () => Promise<void>;
}

const emptyForm: AssetPositionRequest = {
  quantity: 0,
  averagePrice: 0,
  stopLossPrice: null,
  takeProfitPrice: null,
  addBuyPrice: null,
  maxAdditionalBuyAmount: null,
  targetWeightPercent: null,
  riskBudgetPercent: null,
  trailingStopPercent: null,
  active: true,
  note: '',
};

export function AssetPositionPanel({ stock, position, saving = false, editable = false, onSave, onDelete }: Props) {
  const [form, setForm] = useState<AssetPositionRequest>(emptyForm);

  useEffect(() => {
    if (!position) {
      setForm(emptyForm);
      return;
    }
    setForm({
      quantity: position.quantity ?? 0,
      averagePrice: position.averagePrice ?? 0,
      stopLossPrice: position.stopLossPrice ?? null,
      takeProfitPrice: position.takeProfitPrice ?? null,
      addBuyPrice: position.addBuyPrice ?? null,
      maxAdditionalBuyAmount: position.maxAdditionalBuyAmount ?? null,
      targetWeightPercent: position.targetWeightPercent ?? null,
      riskBudgetPercent: position.riskBudgetPercent ?? null,
      trailingStopPercent: position.trailingStopPercent ?? null,
      active: position.active,
      note: position.note ?? '',
    });
  }, [position]);

  const tone = useMemo(() => signalTone(position?.positionStatus, position?.managementSignal), [position]);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (!onSave) return;
    await onSave({
      ...form,
      quantity: Number(form.quantity ?? 0),
      averagePrice: Number(form.averagePrice ?? 0),
      stopLossPrice: nullableNumber(form.stopLossPrice),
      takeProfitPrice: nullableNumber(form.takeProfitPrice),
      addBuyPrice: nullableNumber(form.addBuyPrice),
      maxAdditionalBuyAmount: nullableNumber(form.maxAdditionalBuyAmount),
      targetWeightPercent: nullableNumber(form.targetWeightPercent),
      riskBudgetPercent: nullableNumber(form.riskBudgetPercent),
      trailingStopPercent: nullableNumber(form.trailingStopPercent),
      note: form.note?.trim() || null,
    });
  };

  if (!stock) {
    return (
      <section className="panel asset-panel">
        <div className="empty-state">
          <WalletCards size={26} />
          <p>종목을 선택하면 보유 자산을 설정할 수 있습니다.</p>
        </div>
      </section>
    );
  }

  return (
    <section className={editable ? 'panel asset-panel asset-panel-edit' : 'panel asset-panel'}>
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Portfolio Control</p>
          <h2>보유 자산 관리</h2>
        </div>
        <Badge variant={tone.badge}>{position?.managementSignal ?? '보유 없음'}</Badge>
      </div>

      <div className={`asset-hero ${tone.className}`}>
        <div>
          <span className="asset-icon">
            {position?.hasPosition ? <WalletCards size={18} /> : <Banknote size={18} />}
          </span>
          <div>
            <p>{position?.hasPosition ? '보유 중' : '보유 없음'}</p>
            <strong>{position?.managementSignal ?? '자산 미등록'}</strong>
            <span>{position?.managementSummary ?? '보유 수량과 평균단가를 입력하면 포지션 기준 판단이 활성화됩니다.'}</span>
          </div>
        </div>
        <div className="asset-profit">
          <span>평가손익</span>
          <strong className={Number(position?.unrealizedProfitAmount ?? 0) < 0 ? 'down' : 'up'}>
            {formatSignedMoney(position?.unrealizedProfitAmount, stock.currency)}
          </strong>
          <small>{formatSignedPercent(position?.unrealizedProfitPercent)}</small>
        </div>
      </div>

      <div className="asset-metric-grid">
        <AssetMetric label="보유 수량" value={formatQuantity(position?.quantity)} />
        <AssetMetric label="평균단가" value={formatMoney(position?.averagePrice, stock.currency)} />
        <AssetMetric label="평가금액" value={formatMoney(position?.marketValue, stock.currency)} />
        <AssetMetric label="투입금액" value={formatMoney(position?.investedAmount, stock.currency)} />
        <AssetMetric label="손절 기준" value={formatTrigger(position?.stopLossPrice, position?.stopLossGapPercent, stock.currency)} tone="danger" />
        <AssetMetric label="익절 기준" value={formatTrigger(position?.takeProfitPrice, position?.takeProfitGapPercent, stock.currency)} tone="positive" />
        <AssetMetric label="추가매수" value={formatTrigger(position?.addBuyPrice, position?.addBuyGapPercent, stock.currency)} />
        <AssetMetric label="리스크" value={`${position?.positionStatus ?? '-'} · ${formatPercent(position?.riskBudgetPercent)}`} />
      </div>

      {position?.actionItems?.length ? (
        <div className="asset-action-list">
          {position.actionItems.map((item) => (
            <div key={item}>
              {tone.className === 'danger' ? <AlertTriangle size={15} /> : <ShieldCheck size={15} />}
              <span>{item}</span>
            </div>
          ))}
        </div>
      ) : null}

      {editable && (
        <form className="asset-form" onSubmit={submit}>
          <div className="form-grid asset-form-grid">
            <NumberField label="보유 수량" value={form.quantity} min={0} step="0.0001" onChange={(value) => setForm({ ...form, quantity: value ?? 0 })} />
            <NumberField label="평균단가" value={form.averagePrice} min={0} onChange={(value) => setForm({ ...form, averagePrice: value ?? 0 })} />
            <NumberField label="손절가" value={form.stopLossPrice} min={0} onChange={(value) => setForm({ ...form, stopLossPrice: value })} />
            <NumberField label="익절가" value={form.takeProfitPrice} min={0} onChange={(value) => setForm({ ...form, takeProfitPrice: value })} />
            <NumberField label="추가매수 기준가" value={form.addBuyPrice} min={0} onChange={(value) => setForm({ ...form, addBuyPrice: value })} />
            <NumberField label="추가매수 한도" value={form.maxAdditionalBuyAmount} min={0} onChange={(value) => setForm({ ...form, maxAdditionalBuyAmount: value })} />
            <NumberField label="목표 비중(%)" value={form.targetWeightPercent} min={0} max={100} step="0.1" onChange={(value) => setForm({ ...form, targetWeightPercent: value })} />
            <NumberField label="리스크 한도(%)" value={form.riskBudgetPercent} min={0} max={100} step="0.1" onChange={(value) => setForm({ ...form, riskBudgetPercent: value })} />
            <NumberField label="추적 손절(%)" value={form.trailingStopPercent} min={0} max={100} step="0.1" onChange={(value) => setForm({ ...form, trailingStopPercent: value })} />
            <label className="check-row">
              <input
                type="checkbox"
                checked={Boolean(form.active)}
                onChange={(event) => setForm({ ...form, active: event.target.checked })}
              />
              <span>자산 관리 활성화</span>
            </label>
          </div>
          <label>
            <span>운용 메모</span>
            <textarea
              rows={3}
              value={form.note ?? ''}
              onChange={(event) => setForm({ ...form, note: event.target.value })}
              placeholder="예: 실적 발표 전 추가매수 금지, 1차 익절 후 잔여 물량 추적 손절"
            />
          </label>
          <div className="button-row">
            <Button type="submit" disabled={saving}>
              <Save size={16} />
              자산 저장
            </Button>
            {position?.hasPosition && onDelete && (
              <Button type="button" variant="danger" disabled={saving} onClick={onDelete}>
                <X size={16} />
                보유 삭제
              </Button>
            )}
          </div>
        </form>
      )}
    </section>
  );
}

function NumberField({
  label,
  value,
  min,
  max,
  step = '1',
  onChange,
}: {
  label: string;
  value?: number | null;
  min?: number;
  max?: number;
  step?: string;
  onChange: (value: number | null) => void;
}) {
  return (
    <label>
      <span>{label}</span>
      <input
        type="number"
        min={min}
        max={max}
        step={step}
        value={value ?? ''}
        onChange={(event) => onChange(event.target.value === '' ? null : Number(event.target.value))}
      />
    </label>
  );
}

function AssetMetric({ label, value, tone }: { label: string; value: string; tone?: 'danger' | 'positive' }) {
  return (
    <div className={`asset-metric ${tone ?? ''}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function signalTone(status?: string | null, signal?: string | null): { className: string; badge: 'secondary' | 'positive' | 'warning' | 'danger' } {
  if (status === '높음' || signal?.includes('손절') || signal?.includes('축소')) {
    return { className: 'danger', badge: 'danger' };
  }
  if (signal?.includes('추가') || signal?.includes('익절') || status === '중간') {
    return { className: 'warning', badge: 'warning' };
  }
  if (signal?.includes('유지') || signal?.includes('보호')) {
    return { className: 'positive', badge: 'positive' };
  }
  return { className: 'neutral', badge: 'secondary' };
}

function nullableNumber(value?: number | null) {
  return value == null || Number.isNaN(value) ? null : Number(value);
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

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  const sign = value > 0 ? '+' : '';
  return `${sign}${formatPercent(value)}`;
}

function formatTrigger(price?: number | null, gap?: number | null, currency?: string | null) {
  if (price == null || Number.isNaN(price)) return '-';
  const gapText = gap == null || Number.isNaN(gap) ? '' : ` (${formatSignedPercent(gap)})`;
  return `${formatMoney(price, currency)}${gapText}`;
}
