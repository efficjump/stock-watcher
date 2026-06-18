import { Calculator, Route, Shield, WalletCards } from 'lucide-react';
import type { ReactNode } from 'react';
import { useEffect, useMemo, useState } from 'react';
import type { AnalysisResponse, AssetPosition, RebalanceProposal, StockTarget } from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  analysis?: AnalysisResponse | null;
  position?: AssetPosition | null;
  rebalance?: RebalanceProposal | null;
  compact?: boolean;
}

type TradeAction = 'BUY' | 'SELL';

export function OrderSimulatorPanel({ stock, analysis, position, rebalance, compact = false }: Props) {
  const rebalanceItem = useMemo(
    () => rebalance?.items.find((item) => item.targetId === stock?.id || sameSymbol(item.symbol, stock?.symbol)) ?? null,
    [rebalance?.items, stock?.id, stock?.symbol],
  );
  const defaultPrice = analysis?.price ?? position?.currentPrice ?? stock?.lastPrice ?? position?.averagePrice ?? null;
  const recommendedAmount = rebalanceItem?.tradeAmount == null ? null : Math.abs(rebalanceItem.tradeAmount);
  const recommendedAction: TradeAction =
    rebalanceItem?.action === 'SELL' || analysis?.recommendationAction?.includes('SELL') ? 'SELL' : 'BUY';

  const [action, setAction] = useState<TradeAction>(recommendedAction);
  const [amount, setAmount] = useState<string>(recommendedAmount ? String(roundInput(recommendedAmount)) : '');
  const [price, setPrice] = useState<string>(defaultPrice ? String(roundInput(Number(defaultPrice))) : '');

  useEffect(() => {
    setAction(recommendedAction);
    setAmount(recommendedAmount ? String(roundInput(recommendedAmount)) : '');
    setPrice(defaultPrice ? String(roundInput(Number(defaultPrice))) : '');
  }, [stock?.id, recommendedAction, recommendedAmount, defaultPrice]);

  const simulation = useMemo(
    () =>
      simulateOrder({
        action,
        amount: Number(amount),
        price: Number(price),
        position,
        rebalance,
        targetWeightPercent: rebalanceItem?.targetWeightPercent ?? position?.targetWeightPercent,
        stopLoss: analysis?.tradePlan?.stopLoss ?? position?.stopLossPrice,
      }),
    [action, amount, price, position, rebalance, rebalanceItem?.targetWeightPercent, analysis?.tradePlan?.stopLoss],
  );

  return (
    <section className={compact ? 'order-simulator-panel compact' : 'panel order-simulator-panel'}>
      {!compact && (
        <div className="panel-heading">
          <div>
            <p className="eyebrow">Execution Preview</p>
            <h2>주문 시뮬레이터</h2>
          </div>
          <Calculator size={18} />
        </div>
      )}

      {stock ? (
        <>
          <div className="order-sim-controls">
            <label>
              <span>액션</span>
              <select value={action} onChange={(event) => setAction(event.target.value as TradeAction)}>
                <option value="BUY">매수</option>
                <option value="SELL">매도</option>
              </select>
            </label>
            <label>
              <span>금액</span>
              <input
                type="number"
                min={0}
                step="any"
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                placeholder={recommendedAmount ? formatNumber(recommendedAmount) : '시뮬레이션 금액'}
              />
            </label>
            <label>
              <span>체결가</span>
              <input
                type="number"
                min={0}
                step="any"
                value={price}
                onChange={(event) => setPrice(event.target.value)}
                placeholder={defaultPrice ? formatNumber(Number(defaultPrice)) : '현재가'}
              />
            </label>
            {recommendedAmount != null && (
              <Button type="button" variant="secondary" onClick={() => setAmount(String(roundInput(recommendedAmount)))}>
                <Route size={15} />
                리밸런싱 금액
              </Button>
            )}
          </div>

          <div className="order-sim-grid">
            <SimMetric icon={<Calculator size={15} />} label="예상 수량" value={formatQuantity(simulation.tradeQuantity)} />
            <SimMetric icon={<WalletCards size={15} />} label="주문 후 보유" value={formatQuantity(simulation.nextQuantity)} />
            <SimMetric icon={<Route size={15} />} label="주문 후 비중" value={formatPercent(simulation.nextWeightPercent)} target={formatPercent(simulation.targetWeightPercent)} />
            <SimMetric icon={<Shield size={15} />} label="손절 리스크" value={formatSignedMoney(simulation.riskAmount)} target={formatPercent(simulation.riskPercentOfPortfolio)} tone={Number(simulation.riskAmount ?? 0) > 0 ? 'danger' : undefined} />
          </div>

          <div className="order-sim-foot">
            <span>현금 변화 {formatSignedMoney(simulation.cashDelta)}</span>
            <span>예상 현금 {formatMoney(simulation.nextCash)}</span>
            <span>{simulation.note}</span>
          </div>
        </>
      ) : (
        <div className="empty-state compact">
          <p>종목을 선택하면 매수/매도 금액이 포트폴리오 비중과 리스크에 미치는 영향을 미리 볼 수 있습니다.</p>
        </div>
      )}
    </section>
  );
}

function simulateOrder({
  action,
  amount,
  price,
  position,
  rebalance,
  targetWeightPercent,
  stopLoss,
}: {
  action: TradeAction;
  amount: number;
  price: number;
  position?: AssetPosition | null;
  rebalance?: RebalanceProposal | null;
  targetWeightPercent?: number | null;
  stopLoss?: number | null;
}) {
  const validAmount = Number.isFinite(amount) && amount > 0 ? amount : 0;
  const validPrice = Number.isFinite(price) && price > 0 ? price : 0;
  const tradeQuantity = validPrice > 0 ? validAmount / validPrice : 0;
  const currentQuantity = position?.hasPosition ? Number(position.quantity ?? 0) : 0;
  const nextQuantity = action === 'BUY' ? currentQuantity + tradeQuantity : Math.max(currentQuantity - tradeQuantity, 0);
  const nextValue = nextQuantity * validPrice;
  const currentValue = currentQuantity * validPrice;
  const portfolioValue = Number(rebalance?.portfolioValue ?? 0) > 0 ? Number(rebalance?.portfolioValue) : Math.max(currentValue, nextValue);
  const nextWeightPercent = portfolioValue > 0 ? (nextValue / portfolioValue) * 100 : null;
  const availableCash = Number(rebalance?.availableCash ?? 0);
  const cashDelta = action === 'BUY' ? -validAmount : validAmount;
  const nextCash = rebalance?.availableCash == null ? null : availableCash + cashDelta;
  const riskAmount = stopLoss != null && validPrice > stopLoss ? (validPrice - stopLoss) * nextQuantity : null;
  const riskPercentOfPortfolio = riskAmount != null && portfolioValue > 0 ? (riskAmount / portfolioValue) * 100 : null;
  const note =
    validAmount === 0 || validPrice === 0
      ? '금액과 체결가를 입력하면 계산됩니다.'
      : action === 'BUY'
        ? '매수 후 비중과 손절 리스크를 확인하세요.'
        : '매도 후 잔여 수량과 현금 변화를 확인하세요.';

  return {
    tradeQuantity,
    nextQuantity,
    nextWeightPercent,
    targetWeightPercent,
    riskAmount,
    riskPercentOfPortfolio,
    cashDelta,
    nextCash,
    note,
  };
}

function SimMetric({
  icon,
  label,
  value,
  target,
  tone,
}: {
  icon: ReactNode;
  label: string;
  value: string;
  target?: string;
  tone?: 'danger' | 'positive';
}) {
  return (
    <div className={`order-sim-metric ${tone ?? ''}`}>
      <span>{icon}{label}</span>
      <strong>{value}</strong>
      {target && <small>기준 {target}</small>}
    </div>
  );
}

function sameSymbol(left?: string | null, right?: string | null) {
  return left?.trim().toUpperCase() === right?.trim().toUpperCase();
}

function roundInput(value: number) {
  return Math.round(value * 10000) / 10000;
}

function formatQuantity(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: 6 });
}

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return value.toLocaleString(undefined, { maximumFractionDigits: Math.abs(value) >= 1000 ? 0 : 4 });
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

function formatPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) return '-';
  return `${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}%`;
}
