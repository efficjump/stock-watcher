import {
  createColumnHelper,
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  useReactTable,
  type Column,
  type SortingState,
} from '@tanstack/react-table';
import { ArrowDown, ArrowDownUp, ArrowUp, BrainCircuit, Play, RefreshCw, Zap } from 'lucide-react';
import { FormEvent, useMemo, useState } from 'react';
import type { BacktestResponse, IndicatorMetric } from '../types/api';
import { MarkdownText } from './MarkdownText';
import { Button } from './ui/button';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from './ui/table';

interface Props {
  runs: BacktestResponse[];
  running: boolean;
  onRun: (payload: {
    trainStart: string;
    trainEnd: string;
    testStart: string;
    testEnd: string;
    startingCapital: number;
    feeRatePercent?: number | null;
    slippageRatePercent?: number | null;
    benchmarkSymbol?: string | null;
    includeAi: boolean;
  }) => Promise<void>;
}

const columnHelper = createColumnHelper<IndicatorMetric>();

const metricColumns = [
  columnHelper.accessor((metric) => metric.effectivenessScore ?? -1, {
    id: 'effectiveness',
    header: ({ column }) => <SortableHeader column={column} label="유효성" />,
    cell: ({ row }) => <ScoreCell value={row.original.effectivenessScore} />,
  }),
  columnHelper.accessor('name', {
    header: ({ column }) => <SortableHeader column={column} label="지표" />,
    cell: ({ getValue, row }) => (
      <div className="metric-name-cell">
        <strong>{getValue()}</strong>
        <span>{row.original.code}</span>
      </div>
    ),
  }),
  columnHelper.accessor((metric) => metric.trainAccuracy ?? -1, {
    id: 'trainAccuracy',
    header: ({ column }) => <SortableHeader column={column} label="학습 정확도" />,
    cell: ({ row }) => percent(row.original.trainAccuracy),
  }),
  columnHelper.accessor((metric) => metric.testAccuracy ?? -1, {
    id: 'testAccuracy',
    header: ({ column }) => <SortableHeader column={column} label="테스트 정확도" />,
    cell: ({ row }) => percent(row.original.testAccuracy),
  }),
  columnHelper.accessor((metric) => metric.stabilityScore ?? -1, {
    id: 'stability',
    header: ({ column }) => <SortableHeader column={column} label="안정성" />,
    cell: ({ row }) => percent(row.original.stabilityScore),
  }),
  columnHelper.accessor((metric) => metric.trainSignals + metric.testSignals, {
    id: 'signals',
    header: ({ column }) => <SortableHeader column={column} label="신호" />,
    cell: ({ row }) => `${row.original.trainSignals}/${row.original.testSignals}`,
  }),
  columnHelper.accessor('verdict', {
    header: '판정',
    cell: ({ getValue }) => getValue() ?? '-',
  }),
];

export function BacktestPanel({ runs, running, onRun }: Props) {
  const defaults = useMemo(() => defaultDates(), []);
  const [sorting, setSorting] = useState<SortingState>([{ id: 'effectiveness', desc: true }]);
  const [form, setForm] = useState({
    ...defaults,
    startingCapital: 10000000,
    feeRatePercent: '',
    slippageRatePercent: '',
    benchmarkSymbol: '',
    includeAi: true,
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await onRun({
      trainStart: form.trainStart,
      trainEnd: form.trainEnd,
      testStart: form.testStart,
      testEnd: form.testEnd,
      startingCapital: Number(form.startingCapital),
      feeRatePercent: nullableNumber(form.feeRatePercent),
      slippageRatePercent: nullableNumber(form.slippageRatePercent),
      benchmarkSymbol: form.benchmarkSymbol.trim() || null,
      includeAi: form.includeAi,
    });
  };

  const latest = runs[0];
  const noTrades = latest ? latest.trades === 0 : false;
  const topMetrics = latest
    ? [...latest.metrics]
        .filter((metric) => metric.effectivenessScore != null)
        .sort((a, b) => (b.effectivenessScore ?? 0) - (a.effectivenessScore ?? 0))
        .slice(0, 3)
    : [];
  const metricRows = useMemo(() => latest?.metrics ?? [], [latest]);
  const table = useReactTable({
    data: metricRows,
    columns: metricColumns,
    state: { sorting },
    onSortingChange: setSorting,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
  });

  return (
    <section className="panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Backtest</p>
          <h2>학습/테스트 추천</h2>
        </div>
        <BrainCircuit size={18} />
      </div>

      <form className="backtest-form" onSubmit={submit}>
        <label>
          <span>학습 시작</span>
          <input type="date" value={form.trainStart} onChange={(event) => setForm({ ...form, trainStart: event.target.value })} />
        </label>
        <label>
          <span>학습 종료</span>
          <input type="date" value={form.trainEnd} onChange={(event) => setForm({ ...form, trainEnd: event.target.value })} />
        </label>
        <label>
          <span>테스트 시작</span>
          <input type="date" value={form.testStart} onChange={(event) => setForm({ ...form, testStart: event.target.value })} />
        </label>
        <label>
          <span>테스트 종료</span>
          <input type="date" value={form.testEnd} onChange={(event) => setForm({ ...form, testEnd: event.target.value })} />
        </label>
        <label>
          <span>시작 자본</span>
          <input
            type="number"
            min={1}
            value={form.startingCapital}
            onChange={(event) => setForm({ ...form, startingCapital: Number(event.target.value) })}
          />
        </label>
        <label>
          <span>수수료율(%)</span>
          <input
            type="number"
            min={0}
            step="0.01"
            value={form.feeRatePercent}
            onChange={(event) => setForm({ ...form, feeRatePercent: event.target.value })}
            placeholder="설정값"
          />
        </label>
        <label>
          <span>슬리피지(%)</span>
          <input
            type="number"
            min={0}
            step="0.01"
            value={form.slippageRatePercent}
            onChange={(event) => setForm({ ...form, slippageRatePercent: event.target.value })}
            placeholder="설정값"
          />
        </label>
        <label>
          <span>벤치마크</span>
          <input
            value={form.benchmarkSymbol}
            onChange={(event) => setForm({ ...form, benchmarkSymbol: event.target.value })}
            placeholder="비우면 대상 종목"
          />
        </label>
        <label className="check-row">
          <input
            type="checkbox"
            checked={form.includeAi}
            onChange={(event) => setForm({ ...form, includeAi: event.target.checked })}
          />
          <span>AI 추천 포함</span>
        </label>
        <Button type="submit" disabled={running}>
          {running ? <RefreshCw className="spin" size={16} /> : <Play size={16} />}
          {running ? (form.includeAi ? 'AI 포함 실행 중' : '실행 중') : '실행'}
        </Button>
      </form>

      {latest && (
        <div className="backtest-result">
          <div className={noTrades ? 'simulation-hero neutral' : latest.profitAmount >= 0 ? 'simulation-hero profit' : 'simulation-hero loss'}>
            <div>
              <p className="eyebrow">Simulation Result</p>
              <strong>
                {noTrades
                  ? '거래 없음'
                  : `${latest.profitAmount >= 0 ? '수익' : '손실'} ${formatNumber(Math.abs(latest.profitAmount))}`}
              </strong>
              <span>
                {noTrades
                  ? '테스트 기간에 매수 조건이 충족되지 않아 시작 자본이 그대로 유지되었습니다.'
                  : latest.resultSummary}
              </span>
            </div>
            <div className="simulation-return">{noTrades ? '0회' : formatSignedPercent(latest.returnPercent)}</div>
          </div>

          <div className="metric-grid">
            <Metric label="손익 금액" value={formatSignedNumber(latest.profitAmount)} />
            <Metric label="수익률" value={`${formatNumber(latest.returnPercent)}%`} />
            <Metric label="초과수익" value={formatSignedPercent(latest.excessReturnPercent)} />
            <Metric label="최대낙폭" value={formatSignedPercent(latest.maxDrawdownPercent)} />
            <Metric label="Sharpe" value={formatNumber(latest.sharpeRatio)} />
            <Metric label="거래비용" value={formatNumber(latest.tradeCostAmount)} />
            <Metric label="Walk-forward" value={percent(latest.walkForwardScore)} />
            <Metric label="벤치마크" value={`${latest.benchmarkSymbol ?? '-'} ${formatSignedPercent(latest.benchmarkReturnPercent)}`} />
            <Metric label="최종 자본" value={formatNumber(latest.finalCapital)} />
            <Metric label="거래 횟수" value={`${latest.trades}회`} />
            <Metric label="승률" value={`${formatNumber(latest.winRate * 100)}%`} />
            <Metric label="최고 지표" value={latest.bestIndicatorName ?? latest.bestIndicatorCode ?? '-'} />
          </div>

          {latest.walkForwardWindows.length > 0 && (
            <div className="walk-forward-grid">
              {latest.walkForwardWindows.map((window) => (
                <div className="walk-forward-card" key={`${window.start}-${window.end}`}>
                  <span>{formatDate(window.start)} ~ {formatDate(window.end)}</span>
                  <strong>{formatSignedPercent(window.returnPercent)}</strong>
                  <small>
                    초과 {formatSignedPercent(window.excessReturnPercent)} · MDD {formatSignedPercent(window.maxDrawdownPercent)} · 거래 {window.trades}회
                  </small>
                </div>
              ))}
            </div>
          )}

          {topMetrics.length > 0 && (
            <div className="effective-tools">
              {topMetrics.map((metric, index) => (
                <ToolScoreCard key={metric.code} metric={metric} rank={index + 1} />
              ))}
            </div>
          )}

          <div className="table-wrap smart-table-wrap">
            <Table>
              <TableHeader>
                {table.getHeaderGroups().map((headerGroup) => (
                  <TableRow key={headerGroup.id}>
                    {headerGroup.headers.map((header) => (
                      <TableHead key={header.id}>
                        {header.isPlaceholder
                          ? null
                          : flexRender(header.column.columnDef.header, header.getContext())}
                      </TableHead>
                    ))}
                  </TableRow>
                ))}
              </TableHeader>
              <TableBody>
                {table.getRowModel().rows.map((row) => (
                  <TableRow key={row.id}>
                    {row.getVisibleCells().map((cell) => (
                      <TableCell key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</TableCell>
                    ))}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          {latest.aiRecommendation && (
            <div className="ai-note">
              <div className="section-title">
                <Zap size={16} />
                AI 추천
              </div>
              <MarkdownText value={latest.aiRecommendation} />
            </div>
          )}
        </div>
      )}
    </section>
  );
}

function ToolScoreCard({ metric, rank }: { metric: IndicatorMetric; rank: number }) {
  return (
    <div className="tool-score-card">
      <span>TOP {rank}</span>
      <strong>{metric.name}</strong>
      <b>{percent(metric.effectivenessScore)}</b>
      <small>
        테스트 {percent(metric.testAccuracy)} · 신호 {metric.testSignals}회 · {metric.verdict ?? '판정 없음'}
      </small>
    </div>
  );
}

function SortableHeader({ column, label }: { column: Column<IndicatorMetric, unknown>; label: string }) {
  const sorted = column.getIsSorted();
  const Icon = sorted === 'asc' ? ArrowUp : sorted === 'desc' ? ArrowDown : ArrowDownUp;

  return (
    <button type="button" className="table-sort" onClick={column.getToggleSortingHandler()}>
      <span>{label}</span>
      <Icon size={13} />
    </button>
  );
}

function ScoreCell({ value }: { value?: number | null }) {
  const score = value == null ? null : value * 100;
  const tone = score == null ? 'empty' : score >= 70 ? 'positive' : score >= 50 ? 'warning' : 'danger';

  return <span className={`score-cell ${tone}`}>{percent(value)}</span>;
}

function Metric({ label, value }: { label: string; value: string }) {
  return (
    <div className="metric">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function defaultDates() {
  const today = new Date();
  const testEnd = new Date(today);
  const testStart = new Date(today);
  testStart.setMonth(testStart.getMonth() - 3);
  const trainEnd = new Date(testStart);
  trainEnd.setDate(trainEnd.getDate() - 1);
  const trainStart = new Date(trainEnd);
  trainStart.setFullYear(trainStart.getFullYear() - 1);

  return {
    trainStart: toDateInput(trainStart),
    trainEnd: toDateInput(trainEnd),
    testStart: toDateInput(testStart),
    testEnd: toDateInput(testEnd),
  };
}

function toDateInput(date: Date) {
  return date.toISOString().slice(0, 10);
}

function nullableNumber(value: string | number | null | undefined) {
  if (value == null || value === '') {
    return null;
  }
  const parsed = Number(value);
  return Number.isNaN(parsed) ? null : parsed;
}

function formatDate(value?: string | null) {
  if (!value) {
    return '-';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
  });
}

function percent(value?: number | null) {
  return value == null ? '-' : `${formatNumber(value * 100)}%`;
}

function formatSignedPercent(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${formatNumber(value)}%`;
}

function formatSignedNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : value < 0 ? '-' : '';
  return `${sign}${formatNumber(Math.abs(value))}`;
}

function formatNumber(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return value.toLocaleString(undefined, { maximumFractionDigits: 2 });
}
