import {
  CandlestickSeries,
  ColorType,
  CrosshairMode,
  HistogramSeries,
  LineStyle,
  LineSeries,
  createChart,
  createSeriesMarkers,
  type CandlestickData,
  type HistogramData,
  type LineData,
  type SeriesMarker,
  type Time,
  TickMarkType,
  type UTCTimestamp,
} from 'lightweight-charts';
import { BarChart3, BrainCircuit, RefreshCw, Sparkles, ToggleLeft, ToggleRight } from 'lucide-react';
import { useEffect, useMemo, useRef } from 'react';
import { CHART_INTERVALS, CHART_RANGES } from '../lib/chartOptions';
import { stockDisplayName } from '../lib/display';
import type {
  AnalysisResponse,
  AssetPosition,
  BacktestResponse,
  Candle,
  ChartEvent,
  IndicatorMetric,
  IndicatorSetting,
  IndicatorSignal,
  StockTarget,
} from '../types/api';
import { Button } from './ui/button';

interface Props {
  stock?: StockTarget | null;
  candles: Candle[];
  range: string;
  interval: string;
  loading: boolean;
  analysis?: AnalysisResponse | null;
  assetPosition?: AssetPosition | null;
  backtests?: BacktestResponse[];
  indicatorSettings?: IndicatorSetting[];
  events?: ChartEvent[];
  savingIndicatorId?: number | null;
  onChange: (range: string, interval: string) => void;
  onToggleIndicator?: (code: string) => Promise<void>;
}

type EffectiveIndicatorSource = 'backtest' | 'analysis';

interface EffectiveIndicator {
  code: string;
  name: string;
  applied: boolean;
  settingId?: number;
  params: Record<string, unknown>;
  source: EffectiveIndicatorSource;
  effectivenessScore?: number | null;
  testAccuracy?: number | null;
  testSignals?: number | null;
  currentScore?: number | null;
  currentConfidence?: number | null;
}

interface IndicatorLine {
  label: string;
  color: string;
  data: LineData<Time>[];
}

interface IndicatorOverlay {
  indicator: EffectiveIndicator;
  color: string;
  lines: IndicatorLine[];
  markers: SeriesMarker<Time>[];
  latestValue?: number | null;
  latestScore?: number | null;
}

interface IndicatorComputation {
  lines: IndicatorLine[];
  values: IndicatorValuePoint[];
}

type IndicatorValuePoint = {
  time: Time;
  value?: number | null;
  score?: number | null;
  close: number;
};

type PreparedCandle = {
  time: Time;
  open: number;
  high: number;
  low: number;
  close: number;
  volume?: number | null;
};

type EventMarkerTone = 'positive' | 'danger' | 'neutral';

type EventMarkerGroup = {
  time: Time;
  events: ChartEvent[];
};

const KOREA_TIME_ZONE = 'Asia/Seoul';
const KOREA_LOCALE = 'ko-KR';
const INDICATOR_COLORS = ['#1d4ed8', '#0f766e', '#7c3aed', '#b7791f', '#334155'];
const KOREA_TIME_PARTS = new Intl.DateTimeFormat('en-CA', {
  timeZone: KOREA_TIME_ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
});

export function ChartPanel({
  stock,
  candles,
  range,
  interval,
  loading,
  analysis,
  assetPosition,
  backtests = [],
  indicatorSettings = [],
  events = [],
  savingIndicatorId,
  onChange,
  onToggleIndicator,
}: Props) {
  const chartContainerRef = useRef<HTMLDivElement | null>(null);
  const series = useMemo(() => buildSeries(candles), [candles]);
  const recommendedIndicators = useMemo(
    () => selectEffectiveIndicators(backtests, analysis, indicatorSettings),
    [backtests, analysis, indicatorSettings],
  );
  const appliedIndicators = useMemo(
    () => recommendedIndicators.filter((indicator) => indicator.applied),
    [recommendedIndicators],
  );
  const overlays = useMemo(
    () => buildIndicatorOverlays(series.points, appliedIndicators),
    [series.points, appliedIndicators],
  );
  const eventMarkers = useMemo(
    () => buildEventMarkers(series.points, events),
    [series.points, events],
  );
  const averagePrice = useMemo(() => activeAveragePrice(assetPosition), [assetPosition]);

  useEffect(() => {
    const container = chartContainerRef.current;
    if (!container || series.candles.length === 0) {
      return;
    }

    const chart = createChart(container, {
      autoSize: true,
      layout: {
        background: { type: ColorType.Solid, color: '#ffffff' },
        textColor: '#475467',
        fontFamily:
          'Inter, ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
      },
      grid: {
        vertLines: { color: '#eef2f7' },
        horzLines: { color: '#eef2f7' },
      },
      rightPriceScale: {
        borderVisible: false,
        scaleMargins: { top: 0.08, bottom: 0.26 },
      },
      timeScale: {
        borderVisible: false,
        fixLeftEdge: true,
        fixRightEdge: true,
        timeVisible: isIntradayInterval(interval),
        secondsVisible: false,
        tickMarkFormatter: (time: Time, tickMarkType: TickMarkType) => formatChartTickKst(time, tickMarkType),
      },
      crosshair: {
        mode: CrosshairMode.MagnetOHLC,
        vertLine: { color: '#94a3b8', labelBackgroundColor: '#0f172a' },
        horzLine: { color: '#94a3b8', labelBackgroundColor: '#0f172a' },
      },
      localization: {
        locale: KOREA_LOCALE,
        priceFormatter: (price: number) => formatPrice(price, stock?.currency),
        timeFormatter: (time: Time) => formatChartTimeKst(time, interval),
      },
    });

    const priceSeries = chart.addSeries(CandlestickSeries, {
      upColor: '#059669',
      downColor: '#dc2626',
      borderVisible: false,
      wickUpColor: '#059669',
      wickDownColor: '#dc2626',
      priceLineColor: '#0f172a',
    });
    priceSeries.setData(series.candles);

    if (averagePrice != null) {
      priceSeries.createPriceLine({
        id: 'asset-average-price',
        price: averagePrice,
        color: '#0b5cad',
        lineWidth: 2,
        lineStyle: LineStyle.Dashed,
        lineVisible: true,
        axisLabelVisible: true,
        title: '',
      });
    }

    overlays.forEach((overlay) => {
      overlay.lines.forEach((line) => {
        if (line.data.length === 0) {
          return;
        }
        const lineSeries = chart.addSeries(LineSeries, {
          title: line.label,
          color: line.color,
          lineWidth: 2,
          priceLineVisible: false,
          lastValueVisible: false,
        });
        lineSeries.setData(line.data);
      });
    });

    const markers = [...overlays.flatMap((overlay) => overlay.markers), ...eventMarkers];
    if (markers.length > 0) {
      createSeriesMarkers(priceSeries, markers, { zOrder: 'aboveSeries' });
    }

    if (series.volumes.length > 0) {
      const volumeSeries = chart.addSeries(HistogramSeries, {
        priceFormat: { type: 'volume' },
        priceScaleId: '',
        lastValueVisible: false,
        priceLineVisible: false,
      });
      volumeSeries.priceScale().applyOptions({
        scaleMargins: { top: 0.78, bottom: 0 },
      });
      volumeSeries.setData(series.volumes);
    }

    const firstCandle = series.candles[0];
    const lastVisibleCandle = series.candles[series.candles.length - 1];
    if (firstCandle && lastVisibleCandle) {
      chart.timeScale().setVisibleRange({
        from: firstCandle.time,
        to: lastVisibleCandle.time,
      });
    }

    return () => {
      chart.remove();
    };
  }, [series, overlays, eventMarkers, averagePrice, interval, stock?.currency]);

  const lastCandle = series.candles[series.candles.length - 1];
  const overlayLineCount = overlays.reduce((count, overlay) => count + overlay.lines.length, 0);
  const overlayMarkerCount = overlays.reduce((count, overlay) => count + overlay.markers.length, 0);

  return (
    <section className="panel chart-panel">
      <div className="panel-heading">
        <div>
          <p className="eyebrow">Price Flow</p>
          <h2>{stock ? `${stockDisplayName(stock)} 차트` : '차트'}</h2>
        </div>
        <div className="toolbar">
          {loading && <RefreshCw className="spin" size={17} />}
          <label className="chart-select-control">
            <span>기간</span>
            <select value={range} onChange={(event) => onChange(event.target.value, interval)}>
              {CHART_RANGES.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </select>
          </label>
          <label className="chart-select-control">
            <span>간격</span>
            <select value={interval} onChange={(event) => onChange(range, event.target.value)}>
              {CHART_INTERVALS.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </select>
          </label>
          <Button type="button" variant="secondary" size="sm" disabled={!stock || loading} onClick={() => onChange(range, interval)}>
            <RefreshCw className={loading ? 'spin' : undefined} size={15} />
            {loading ? '새로고침 중' : '새로고침'}
          </Button>
        </div>
      </div>

      <div className="chart-shell">
        {series.candles.length > 0 ? (
          <>
            <div className="chart-meta-row">
              <span>캔들 {series.candles.length.toLocaleString()}개</span>
              <span>마지막 종가 {lastCandle ? formatPrice(lastCandle.close, stock?.currency) : '-'}</span>
              {averagePrice != null && <span>보유 평단 {formatPrice(averagePrice, stock?.currency)}</span>}
              <span>추천 지표 {recommendedIndicators.length}개</span>
              <span>적용 지표 {appliedIndicators.length}개</span>
              <span>차트 신호 {overlayMarkerCount}개</span>
              <span>이벤트 마커 {eventMarkers.length}개</span>
              <span>한국시간 KST</span>
              <span>TradingView Lightweight Charts</span>
            </div>
            <IndicatorOverlaySummary
              indicators={recommendedIndicators}
              lineCount={overlayLineCount}
              savingIndicatorId={savingIndicatorId}
              onToggleIndicator={onToggleIndicator}
            />
            <EventMarkerSummary events={events} />
            <div ref={chartContainerRef} className="chart-wrap tradingview-chart" />
          </>
        ) : (
          <div className="empty-state">
            <BarChart3 size={26} />
            <p>차트 대기 중입니다.</p>
          </div>
        )}
      </div>
    </section>
  );
}

function IndicatorOverlaySummary({
  indicators,
  lineCount,
  savingIndicatorId,
  onToggleIndicator,
}: {
  indicators: EffectiveIndicator[];
  lineCount: number;
  savingIndicatorId?: number | null;
  onToggleIndicator?: (code: string) => Promise<void>;
}) {
  if (indicators.length === 0) {
    return (
      <div className="chart-layer-empty">
        <BrainCircuit size={15} />
        <span>백테스트나 최근 분석을 실행하면 종목별 유효 지표가 차트에 자동 표시됩니다.</span>
      </div>
    );
  }

  return (
    <div className="chart-insight-strip">
      <div className="chart-layer-title">
        <Sparkles size={16} />
        <div>
          <strong>종목별 유효 지표</strong>
          <span>최근 백테스트 우선 · 없으면 현재 분석 신호 기준</span>
        </div>
      </div>
      <div className="indicator-chip-list">
        {indicators.map((indicator, index) => {
          const busy = indicator.settingId != null && savingIndicatorId === indicator.settingId;
          const canToggle = Boolean(onToggleIndicator && indicator.settingId != null && !busy);
          const statusLabel = busy ? '저장 중' : indicator.applied ? '적용' : '미적용';
          const color = INDICATOR_COLORS[index % INDICATOR_COLORS.length];

          return (
            <button
              key={`${indicator.code}-${index}`}
              type="button"
              className={`indicator-chip indicator-toggle ${indicator.applied ? 'applied' : 'inactive'}`}
              disabled={!canToggle}
              aria-pressed={indicator.applied}
              aria-busy={busy}
              onClick={() => {
                if (onToggleIndicator) {
                  void onToggleIndicator(indicator.code);
                }
              }}
            >
              <span className="legend-dot" style={{ background: indicator.applied ? color : '#98a2b3' }} />
              <div className="indicator-chip-content">
                <div className="indicator-chip-top">
                  <strong>{indicator.name}</strong>
                  <span className={`indicator-state ${indicator.applied ? 'applied' : 'inactive'}`}>
                    {indicator.applied ? <ToggleRight size={14} /> : <ToggleLeft size={14} />}
                    {statusLabel}
                  </span>
                </div>
                <small>
                  {indicator.source === 'backtest'
                    ? `유효성 ${formatPercentValue(indicator.effectivenessScore)} · 테스트 ${formatPercentValue(
                        indicator.testAccuracy,
                      )}`
                    : `현재 점수 ${formatSignedDecimal(indicator.currentScore)} · 신뢰도 ${formatPercentValue(
                        indicator.currentConfidence,
                      )}`}
                </small>
              </div>
            </button>
          );
        })}
      </div>
      <span className="chart-layer-count">
        {lineCount > 0 ? `적용 오버레이 ${lineCount}개` : '신호 마커 중심'}
      </span>
    </div>
  );
}

function EventMarkerSummary({ events }: { events: ChartEvent[] }) {
  const visible = events.filter((event) => event.time).slice(0, 4);
  if (visible.length === 0) {
    return null;
  }
  return (
    <div className="chart-event-strip">
      {visible.map((event) => (
        <a
          key={event.id}
          href={event.url ?? '#'}
          target="_blank"
          rel="noreferrer"
          className={`chart-event-chip ${event.tone}`}
          onClick={(eventClick) => {
            if (!event.url) {
              eventClick.preventDefault();
            }
          }}
        >
          <span>{event.label}</span>
          <strong>{event.title}</strong>
        </a>
      ))}
    </div>
  );
}

function buildSeries(candles: Candle[]) {
  type PreparedPoint = {
    candle: CandlestickData;
    point: PreparedCandle;
    volume: HistogramData | null;
  };

  const ordered: PreparedPoint[] = [];
  candles.forEach((candle) => {
    const time = toChartTime(candle.time);
    if (!time || !isFiniteNumber(candle.close)) {
      return;
    }
    const close = candle.close;
    const open = isFiniteNumber(candle.open) ? candle.open : close;
    const high = Math.max(isFiniteNumber(candle.high) ? candle.high : close, open, close);
    const low = Math.min(isFiniteNumber(candle.low) ? candle.low : close, open, close);
    ordered.push({
      candle: { time, open, high, low, close },
      point: { time, open, high, low, close, volume: candle.volume },
      volume:
        isFiniteNumber(candle.volume) && candle.volume > 0
          ? {
              time,
              value: candle.volume,
              color: close >= open ? 'rgba(5, 150, 105, 0.24)' : 'rgba(220, 38, 38, 0.22)',
            }
          : null,
    });
  });
  ordered.sort((left, right) => chartTimeKey(left.candle.time) - chartTimeKey(right.candle.time));

  const deduped = new Map<number, (typeof ordered)[number]>();
  ordered.forEach((item) => {
    deduped.set(chartTimeKey(item.candle.time), item);
  });

  const values = [...deduped.values()];
  return {
    candles: values.map((item) => item.candle),
    points: values.map((item) => item.point),
    volumes: values.flatMap((item) => (item.volume ? [item.volume] : [])),
  };
}

function selectEffectiveIndicators(
  backtests: BacktestResponse[],
  analysis?: AnalysisResponse | null,
  indicatorSettings: IndicatorSetting[] = [],
): EffectiveIndicator[] {
  const settingByCode = new Map(indicatorSettings.map((setting) => [normalizeCode(setting.code), setting]));
  const latestBacktest = backtests.find((run) => run.metrics.length > 0);

  if (latestBacktest) {
    const ranked = latestBacktest.metrics
      .filter((metric) => metric.effectivenessScore != null && metric.testSignals > 0)
      .sort(compareMetrics)
      .slice(0, 3)
      .map((metric) => fromMetric(metric, settingByCode.get(normalizeCode(metric.code))));

    if (ranked.length > 0) {
      return ranked;
    }
  }

  return (analysis?.indicators ?? [])
    .filter((signal) => Number.isFinite(signal.score) || Number.isFinite(signal.confidence))
    .sort(compareSignals)
    .slice(0, 3)
    .map((signal) => fromSignal(signal, settingByCode.get(normalizeCode(signal.code))));
}

function fromMetric(metric: IndicatorMetric, setting?: IndicatorSetting): EffectiveIndicator {
  return {
    code: normalizeCode(metric.code),
    name: metric.name,
    applied: setting?.enabled ?? true,
    settingId: setting?.id,
    params: parseParams(setting),
    source: 'backtest',
    effectivenessScore: metric.effectivenessScore,
    testAccuracy: metric.testAccuracy,
    testSignals: metric.testSignals,
  };
}

function fromSignal(signal: IndicatorSignal, setting?: IndicatorSetting): EffectiveIndicator {
  return {
    code: normalizeCode(signal.code),
    name: signal.name,
    applied: setting?.enabled ?? true,
    settingId: setting?.id,
    params: parseParams(setting),
    source: 'analysis',
    currentScore: signal.score,
    currentConfidence: signal.confidence,
  };
}

function compareMetrics(left: IndicatorMetric, right: IndicatorMetric) {
  return (
    nullToZero(right.effectivenessScore) - nullToZero(left.effectivenessScore) ||
    nullToZero(right.testAccuracy) - nullToZero(left.testAccuracy) ||
    right.testSignals - left.testSignals ||
    left.name.localeCompare(right.name)
  );
}

function compareSignals(left: IndicatorSignal, right: IndicatorSignal) {
  const leftScore = Math.abs(left.score ?? 0) * nullToZero(left.confidence);
  const rightScore = Math.abs(right.score ?? 0) * nullToZero(right.confidence);
  return rightScore - leftScore || left.name.localeCompare(right.name);
}

function buildIndicatorOverlays(points: PreparedCandle[], indicators: EffectiveIndicator[]): IndicatorOverlay[] {
  if (points.length < 2 || indicators.length === 0) {
    return [];
  }

  return indicators
    .map((indicator, index) => {
      const color = INDICATOR_COLORS[index % INDICATOR_COLORS.length];
      const computation = calculateIndicator(points, indicator, color);
      const latest = lastValuePoint(computation.values);
      return {
        indicator,
        color,
        lines: computation.lines,
        markers: buildSignalMarkers(computation.values, indicator, color),
        latestValue: latest?.value ?? null,
        latestScore: latest?.score ?? null,
      };
    })
    .filter((overlay) => overlay.lines.length > 0 || overlay.markers.length > 0 || overlay.latestScore != null);
}

function calculateIndicator(points: PreparedCandle[], indicator: EffectiveIndicator, color: string): IndicatorComputation {
  const params = indicator.params;
  switch (indicator.code) {
    case 'RSI':
      return rsiOverlay(points, indicator, params);
    case 'RSA':
      return rsaOverlay(points, indicator, params);
    case 'SMA_CROSS':
      return movingAverageOverlay(points, indicator, params, color, false);
    case 'EMA_CROSS':
      return movingAverageOverlay(points, indicator, params, color, true);
    case 'MACD':
      return macdOverlay(points, indicator, params);
    case 'BOLLINGER':
      return bollingerOverlay(points, indicator, params, color);
    case 'STOCHASTIC':
      return stochasticOverlay(points, indicator, params);
    case 'ATR':
      return atrOverlay(points, indicator, params);
    case 'ADX':
      return adxOverlay(points, indicator, params);
    case 'OBV':
      return obvOverlay(points, indicator, params);
    case 'MOMENTUM':
      return momentumOverlay(points, indicator, params);
    case 'ROC':
      return rocOverlay(points, indicator, params);
    case 'CCI':
      return cciOverlay(points, indicator, params);
    case 'WILLIAMS_R':
      return williamsROverlay(points, indicator, params);
    case 'MFI':
      return mfiOverlay(points, indicator, params);
    case 'VWAP_DEVIATION':
      return vwapOverlay(points, indicator, params, color);
    case 'DONCHIAN':
      return donchianOverlay(points, indicator, params, color);
    default:
      return { lines: [], values: [] };
  }
}

function rsiOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const oversold = numberParam(params, 'oversold', 30);
  const overbought = numberParam(params, 'overbought', 70);
  const closes = points.map((point) => point.close);
  const values = points.map((point, index) => {
    const value = calculateRsi(closes, index, period);
    let score: number | null = null;
    if (value != null) {
      if (value < oversold) {
        score = clamp((oversold - value) / oversold + 0.25, 0, 1);
      } else if (value > overbought) {
        score = -clamp((value - overbought) / (100 - overbought) + 0.25, 0, 1);
      } else {
        score = clamp((50 - value) / 70, -0.25, 0.25);
      }
    }
    return valuePoint(point, value, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function rsaOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const shortPeriod = intParam(params, 'shortPeriod', 7);
  const longPeriod = intParam(params, 'longPeriod', 28);
  const closes = points.map((point) => point.close);
  const values = points.map((point, index) => {
    const shortRoc = rocAt(closes, index, shortPeriod);
    const longRoc = rocAt(closes, index, longPeriod);
    const value = shortRoc == null || longRoc == null ? null : shortRoc - longRoc;
    return valuePoint(point, value, value == null ? null : clamp(value * 4, -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function movingAverageOverlay(
  points: PreparedCandle[],
  indicator: EffectiveIndicator,
  params: Record<string, unknown>,
  color: string,
  exponential: boolean,
): IndicatorComputation {
  const shortPeriod = intParam(params, 'shortPeriod', exponential ? 12 : 20);
  const longPeriod = intParam(params, 'longPeriod', exponential ? 26 : 50);
  const closes = points.map((point) => point.close);
  const shortValues = exponential ? emaSeries(closes, shortPeriod) : smaSeries(closes, shortPeriod);
  const longValues = exponential ? emaSeries(closes, longPeriod) : smaSeries(closes, longPeriod);
  const values = points.map((point, index) => {
    const shortValue = shortValues[index];
    const longValue = longValues[index];
    const spread = shortValue == null || longValue == null ? null : (shortValue - longValue) / point.close;
    return valuePoint(point, spread == null ? null : spread * 100, spread == null ? null : clamp(spread * 20, -1, 1));
  });
  return {
    lines: [
      lineFromValues(`${indicator.name} 단기 ${shortPeriod}`, color, points, shortValues),
      lineFromValues(`${indicator.name} 장기 ${longPeriod}`, fadeColor(color), points, longValues),
    ].filter((line) => line.data.length > 0),
    values: withIndicatorBias(values, indicator),
  };
}

function macdOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const fast = intParam(params, 'fast', 12);
  const slow = intParam(params, 'slow', 26);
  const signalPeriod = intParam(params, 'signal', 9);
  const closes = points.map((point) => point.close);
  const fastEma = emaSeries(closes, fast);
  const slowEma = emaSeries(closes, slow);
  const macdLine = fastEma.map((value, index) => (value == null || slowEma[index] == null ? null : value - (slowEma[index] ?? 0)));
  const signalLine = emaSeriesFromNullable(macdLine, signalPeriod);
  const values = points.map((point, index) => {
    const macd = macdLine[index];
    const signal = signalLine[index];
    const histogram = macd == null || signal == null ? null : macd - signal;
    return valuePoint(point, histogram, histogram == null ? null : clamp((histogram / point.close) * 25, -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function bollingerOverlay(
  points: PreparedCandle[],
  indicator: EffectiveIndicator,
  params: Record<string, unknown>,
  color: string,
): IndicatorComputation {
  const period = intParam(params, 'period', 20);
  const deviation = numberParam(params, 'deviation', 2);
  const closes = points.map((point) => point.close);
  const middle = smaSeries(closes, period);
  const upper: Array<number | null> = [];
  const lower: Array<number | null> = [];
  const values = points.map((point, index) => {
    const window = closes.slice(index + 1 - period, index + 1);
    if (window.length < period) {
      upper.push(null);
      lower.push(null);
      return valuePoint(point, null, null);
    }
    const mean = middle[index] ?? average(window);
    const std = standardDeviation(window, mean);
    const up = mean + deviation * std;
    const down = mean - deviation * std;
    upper.push(up);
    lower.push(down);
    const width = Math.max(up - down, point.close * 0.0001);
    const position = (point.close - mean) / width;
    let score = clamp(-position * 1.8, -1, 1);
    if (point.close < down) {
      score = clamp(score + 0.35, -1, 1);
    } else if (point.close > up) {
      score = clamp(score - 0.35, -1, 1);
    }
    return valuePoint(point, position, score);
  });
  return {
    lines: [
      lineFromValues(`${indicator.name} 상단`, fadeColor(color), points, upper),
      lineFromValues(`${indicator.name} 중심`, color, points, middle),
      lineFromValues(`${indicator.name} 하단`, fadeColor(color), points, lower),
    ].filter((line) => line.data.length > 0),
    values: withIndicatorBias(values, indicator),
  };
}

function stochasticOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const oversold = numberParam(params, 'oversold', 20);
  const overbought = numberParam(params, 'overbought', 80);
  const values = points.map((point, index) => {
    const window = points.slice(index + 1 - period, index + 1);
    if (window.length < period) {
      return valuePoint(point, null, null);
    }
    const high = Math.max(...window.map((item) => item.high));
    const low = Math.min(...window.map((item) => item.low));
    if (high === low) {
      return valuePoint(point, null, null);
    }
    const value = ((point.close - low) / (high - low)) * 100;
    let score;
    if (value < oversold) {
      score = clamp((oversold - value) / oversold + 0.2, 0, 1);
    } else if (value > overbought) {
      score = -clamp((value - overbought) / (100 - overbought) + 0.2, 0, 1);
    } else {
      score = clamp((50 - value) / 80, -0.25, 0.25);
    }
    return valuePoint(point, value, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function atrOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const values = points.map((point, index) => {
    if (index <= period) {
      return valuePoint(point, null, null);
    }
    const ranges = points.slice(index + 1 - period, index + 1).map((item, offset) => {
      const sourceIndex = index + 1 - period + offset;
      return trueRange(item, points[sourceIndex - 1]?.close ?? item.close);
    });
    const atr = average(ranges);
    const previous = points[index - period].close;
    const trend = (point.close - previous) / previous;
    const volatility = Math.max(atr / point.close, 0.0001);
    return valuePoint(point, volatility * 100, clamp(trend / (volatility * 3), -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function adxOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const values = points.map((point, index) => {
    if (index < period * 2) {
      return valuePoint(point, null, null);
    }
    const dxValues: number[] = [];
    for (let cursor = Math.max(period, index - period + 1); cursor <= index; cursor += 1) {
      const window = points.slice(cursor + 1 - period, cursor + 1);
      let plusDm = 0;
      let minusDm = 0;
      let trueRangeSum = 0;
      window.forEach((current, offset) => {
        const sourceIndex = cursor + 1 - period + offset;
        const previous = points[sourceIndex - 1];
        if (!previous) {
          return;
        }
        const upMove = current.high - previous.high;
        const downMove = previous.low - current.low;
        plusDm += upMove > downMove && upMove > 0 ? upMove : 0;
        minusDm += downMove > upMove && downMove > 0 ? downMove : 0;
        trueRangeSum += trueRange(current, previous.close);
      });
      if (trueRangeSum > 0) {
        const plusDi = (100 * plusDm) / trueRangeSum;
        const minusDi = (100 * minusDm) / trueRangeSum;
        const denominator = plusDi + minusDi;
        if (denominator > 0) {
          dxValues.push((100 * Math.abs(plusDi - minusDi)) / denominator);
        }
      }
    }
    if (dxValues.length === 0) {
      return valuePoint(point, null, null);
    }
    const value = average(dxValues);
    const previous = points[index - period].close;
    const direction = point.close >= previous ? 1 : -1;
    return valuePoint(point, value, value < 18 ? 0 : clamp((direction * (value - 18)) / 35, -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function obvOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const lookback = intParam(params, 'lookback', 14);
  const obv: number[] = [];
  let current = 0;
  points.forEach((point, index) => {
    if (index > 0) {
      const previous = points[index - 1];
      const volume = point.volume ?? 0;
      if (point.close > previous.close) {
        current += volume;
      } else if (point.close < previous.close) {
        current -= volume;
      }
    }
    obv.push(current);
  });
  const values = points.map((point, index) => {
    if (index < lookback + 1) {
      return valuePoint(point, null, null);
    }
    const averageVolume = average(points.slice(index + 1 - lookback, index + 1).map((item) => item.volume ?? 0));
    const score = clamp((obv[index] - obv[index - lookback]) / Math.max(averageVolume * lookback, 1), -1, 1);
    return valuePoint(point, score, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function momentumOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 10);
  const closes = points.map((point) => point.close);
  const values = points.map((point, index) => {
    const value = rocAt(closes, index, period);
    return valuePoint(point, value == null ? null : value * 100, value == null ? null : clamp(value * 8, -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function rocOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 12);
  const closes = points.map((point) => point.close);
  const values = points.map((point, index) => {
    const value = rocAt(closes, index, period);
    return valuePoint(point, value == null ? null : value * 100, value == null ? null : clamp(value * 7, -1, 1));
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function cciOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 20);
  const typicalPrices = points.map((point) => (point.high + point.low + point.close) / 3);
  const values = points.map((point, index) => {
    const window = typicalPrices.slice(index + 1 - period, index + 1);
    if (window.length < period) {
      return valuePoint(point, null, null);
    }
    const mean = average(window);
    const meanDeviation = average(window.map((value) => Math.abs(value - mean)));
    if (meanDeviation === 0) {
      return valuePoint(point, null, null);
    }
    const value = (window[window.length - 1] - mean) / (0.015 * meanDeviation);
    let score;
    if (value < -100) {
      score = clamp(Math.abs(value + 100) / 180 + 0.25, 0, 1);
    } else if (value > 100) {
      score = -clamp(Math.abs(value - 100) / 180 + 0.25, 0, 1);
    } else {
      score = clamp(-value / 300, -0.3, 0.3);
    }
    return valuePoint(point, value, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function williamsROverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const values = points.map((point, index) => {
    const window = points.slice(index + 1 - period, index + 1);
    if (window.length < period) {
      return valuePoint(point, null, null);
    }
    const high = Math.max(...window.map((item) => item.high));
    const low = Math.min(...window.map((item) => item.low));
    if (high === low) {
      return valuePoint(point, null, null);
    }
    const value = ((high - point.close) / (high - low)) * -100;
    let score;
    if (value < -80) {
      score = clamp((-80 - value) / 20 + 0.2, 0, 1);
    } else if (value > -20) {
      score = -clamp((value + 20) / 20 + 0.2, 0, 1);
    } else {
      score = clamp((-50 - value) / 90, -0.25, 0.25);
    }
    return valuePoint(point, value, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function mfiOverlay(points: PreparedCandle[], indicator: EffectiveIndicator, params: Record<string, unknown>): IndicatorComputation {
  const period = intParam(params, 'period', 14);
  const values = points.map((point, index) => {
    if (index < period) {
      return valuePoint(point, null, null);
    }
    let positive = 0;
    let negative = 0;
    for (let cursor = index + 1 - period; cursor <= index; cursor += 1) {
      const current = points[cursor];
      const previous = points[cursor - 1];
      if (!previous) {
        continue;
      }
      const typical = (current.high + current.low + current.close) / 3;
      const previousTypical = (previous.high + previous.low + previous.close) / 3;
      const flow = typical * (current.volume ?? 0);
      if (typical > previousTypical) {
        positive += flow;
      } else if (typical < previousTypical) {
        negative += flow;
      }
    }
    if (positive + negative === 0) {
      return valuePoint(point, null, null);
    }
    const value = negative === 0 ? 100 : 100 - 100 / (1 + positive / negative);
    let score;
    if (value < 20) {
      score = clamp((20 - value) / 20 + 0.2, 0, 1);
    } else if (value > 80) {
      score = -clamp((value - 80) / 20 + 0.2, 0, 1);
    } else {
      score = clamp((50 - value) / 90, -0.25, 0.25);
    }
    return valuePoint(point, value, score);
  });
  return { lines: [], values: withIndicatorBias(values, indicator) };
}

function vwapOverlay(
  points: PreparedCandle[],
  indicator: EffectiveIndicator,
  params: Record<string, unknown>,
  color: string,
): IndicatorComputation {
  const period = intParam(params, 'period', 30);
  const vwapValues = points.map((point, index) => {
    const window = points.slice(index + 1 - period, index + 1);
    if (window.length < period) {
      return null;
    }
    let money = 0;
    let volume = 0;
    window.forEach((item) => {
      const typical = (item.high + item.low + item.close) / 3;
      const itemVolume = item.volume ?? 0;
      money += typical * itemVolume;
      volume += itemVolume;
    });
    return volume === 0 ? null : money / volume;
  });
  const values = points.map((point, index) => {
    const vwap = vwapValues[index];
    const deviation = vwap == null ? null : (point.close - vwap) / vwap;
    return valuePoint(point, deviation == null ? null : deviation * 100, deviation == null ? null : clamp(-deviation * 10, -1, 1));
  });
  return {
    lines: [lineFromValues(`${indicator.name} ${period}`, color, points, vwapValues)].filter((line) => line.data.length > 0),
    values: withIndicatorBias(values, indicator),
  };
}

function donchianOverlay(
  points: PreparedCandle[],
  indicator: EffectiveIndicator,
  params: Record<string, unknown>,
  color: string,
): IndicatorComputation {
  const period = intParam(params, 'period', 20);
  const upper: Array<number | null> = [];
  const lower: Array<number | null> = [];
  const values = points.map((point, index) => {
    const previousWindow = points.slice(index - period, index);
    if (previousWindow.length < period) {
      upper.push(null);
      lower.push(null);
      return valuePoint(point, null, null);
    }
    const high = Math.max(...previousWindow.map((item) => item.high));
    const low = Math.min(...previousWindow.map((item) => item.low));
    upper.push(high);
    lower.push(low);
    if (high === low) {
      return valuePoint(point, null, null);
    }
    const position = (point.close - low) / (high - low);
    const score = position > 1 ? 0.9 : position < 0 ? -0.9 : clamp((position - 0.5) * 1.4, -0.6, 0.6);
    return valuePoint(point, position, score);
  });
  return {
    lines: [
      lineFromValues(`${indicator.name} 상단`, color, points, upper),
      lineFromValues(`${indicator.name} 하단`, fadeColor(color), points, lower),
    ].filter((line) => line.data.length > 0),
    values: withIndicatorBias(values, indicator),
  };
}

function buildSignalMarkers(
  values: IndicatorValuePoint[],
  indicator: EffectiveIndicator,
  color: string,
): SeriesMarker<Time>[] {
  const scored = values.filter((point) => point.score != null && Math.abs(point.score) > 0);
  if (scored.length === 0) {
    return [];
  }
  const limit = Math.max(6, Math.min(18, Math.round(Math.sqrt(scored.length))));
  return [...scored]
    .sort((left, right) => Math.abs(right.score ?? 0) - Math.abs(left.score ?? 0))
    .slice(0, limit)
    .sort((left, right) => chartTimeKey(left.time) - chartTimeKey(right.time))
    .map((point, index) => {
      const score = point.score ?? 0;
      return {
        id: `${indicator.code}-${index}-${chartTimeKey(point.time)}`,
        time: point.time,
        position: score >= 0 ? 'belowBar' : 'aboveBar',
        shape: score >= 0 ? 'arrowUp' : 'arrowDown',
        color: score >= 0 ? '#0f8b5f' : '#d92d20',
        text: `${indicator.name} ${score >= 0 ? '매수' : '매도'}`,
        size: Math.min(1.35, 0.86 + Math.abs(score) * 0.38 + (color === INDICATOR_COLORS[0] ? 0.06 : 0)),
      };
    });
}

function buildEventMarkers(points: PreparedCandle[], events: ChartEvent[]): SeriesMarker<Time>[] {
  if (points.length === 0 || events.length === 0) {
    return [];
  }

  const groups = new Map<number, EventMarkerGroup>();
  const used = new Set<string>();
  events
    .filter((event) => event.time)
    .forEach((event) => {
      const time = nearestPointTime(points, event.time);
      if (!time) {
        return;
      }

      const timeKey = chartTimeKey(time);
      const eventKey = eventMarkerIdentity(event, timeKey);
      if (used.has(eventKey)) {
        return;
      }
      used.add(eventKey);

      const group = groups.get(timeKey);
      if (group) {
        group.events.push(event);
        return;
      }
      groups.set(timeKey, { time, events: [event] });
    });

  return [...groups.values()]
    .sort((left, right) => chartTimeKey(left.time) - chartTimeKey(right.time))
    .map(eventGroupMarker);
}

function eventGroupMarker(group: EventMarkerGroup): SeriesMarker<Time> {
  const tone = dominantEventTone(group.events);
  const positive = tone === 'positive';
  const danger = tone === 'danger';
  const hasOnlyMemos = group.events.every((event) => event.type === 'MEMO');

  return {
    id: eventGroupId(group),
    time: group.time,
    position: positive ? 'belowBar' : 'aboveBar',
    shape: hasOnlyMemos ? 'circle' : positive ? 'arrowUp' : danger ? 'arrowDown' : 'circle',
    color: positive ? '#0f8b5f' : danger ? '#d92d20' : '#1d4ed8',
    text: eventGroupLabel(group.events),
    size: hasOnlyMemos ? 0.9 : Math.min(1.36, 1.02 + Math.log1p(group.events.length) * 0.09),
  };
}

function eventGroupId(group: EventMarkerGroup) {
  const timeKey = chartTimeKey(group.time);
  const signature = group.events.map((event) => eventMarkerIdentity(event, timeKey)).sort().join('|');
  return `events:${timeKey}:${signature}`;
}

function eventMarkerIdentity(event: ChartEvent, timeKey: number) {
  const identity = event.type === 'MEMO' ? event.id : event.url ?? event.title ?? event.id;
  return `${event.type}:${normalizeEventText(identity)}:${timeKey}`;
}

function eventGroupLabel(events: ChartEvent[]) {
  const memoCount = events.filter((event) => event.type === 'MEMO').length;
  const news = events.filter((event) => event.type !== 'MEMO');
  if (news.length === 0) {
    return memoCount > 1 ? `메모 ${memoCount}` : '메모';
  }
  if (memoCount > 0) {
    return `이벤트 ${events.length}`;
  }

  const counts = countEventTones(news);
  if (counts.positive > 0 && counts.danger === 0 && counts.neutral === 0) {
    return counts.positive > 1 ? `호재 ${counts.positive}` : '호재';
  }
  if (counts.danger > 0 && counts.positive === 0 && counts.neutral === 0) {
    return counts.danger > 1 ? `악재 ${counts.danger}` : '악재';
  }
  return news.length > 1 ? `뉴스 ${news.length}` : news[0]?.label || '뉴스';
}

function dominantEventTone(events: ChartEvent[]): EventMarkerTone {
  const news = events.filter((event) => event.type !== 'MEMO');
  if (news.length === 0) {
    return 'neutral';
  }
  const averageScore =
    news.reduce((sum, event) => sum + normalizedEventScore(event), 0) / Math.max(news.length, 1);
  if (averageScore > 0.15) {
    return 'positive';
  }
  if (averageScore < -0.15) {
    return 'danger';
  }
  return 'neutral';
}

function normalizedEventScore(event: ChartEvent) {
  if (isFiniteNumber(event.score)) {
    return clamp(event.score, -1, 1);
  }
  const tone = normalizedEventTone(event);
  return tone === 'positive' ? 0.2 : tone === 'danger' ? -0.2 : 0;
}

function countEventTones(events: ChartEvent[]) {
  return events.reduce(
    (counts, event) => {
      counts[normalizedEventTone(event)] += 1;
      return counts;
    },
    { positive: 0, danger: 0, neutral: 0 } satisfies Record<EventMarkerTone, number>,
  );
}

function normalizedEventTone(event: ChartEvent): EventMarkerTone {
  if (event.tone === 'positive' || event.label?.includes('호재')) {
    return 'positive';
  }
  if (event.tone === 'danger' || event.label?.includes('악재')) {
    return 'danger';
  }
  if (isFiniteNumber(event.score)) {
    return event.score > 0.15 ? 'positive' : event.score < -0.15 ? 'danger' : 'neutral';
  }
  return 'neutral';
}

function normalizeEventText(value: string) {
  return value.trim().toLowerCase().replace(/\s+/g, ' ');
}

function nearestPointTime(points: PreparedCandle[], value?: string | null): Time | null {
  if (!value) {
    return null;
  }
  const eventTime = toChartTime(value);
  if (!eventTime) {
    return null;
  }
  const target = chartTimeKey(eventTime);
  let nearest = points[0]?.time ?? null;
  let nearestDistance = nearest == null ? Number.POSITIVE_INFINITY : Math.abs(chartTimeKey(nearest) - target);
  for (const point of points) {
    const distance = Math.abs(chartTimeKey(point.time) - target);
    if (distance < nearestDistance) {
      nearest = point.time;
      nearestDistance = distance;
    }
  }
  return nearest;
}

function lineFromValues(
  label: string,
  color: string,
  points: PreparedCandle[],
  values: Array<number | null | undefined>,
): IndicatorLine {
  return {
    label,
    color,
    data: values.flatMap((value, index) =>
      value == null || !Number.isFinite(value) ? [] : [{ time: points[index].time, value }],
    ),
  };
}

function valuePoint(point: PreparedCandle, value?: number | null, score?: number | null): IndicatorValuePoint {
  return {
    time: point.time,
    value: value == null || !Number.isFinite(value) ? null : round(value),
    score: score == null || !Number.isFinite(score) ? null : round(clamp(score, -1, 1)),
    close: point.close,
  };
}

function withIndicatorBias(values: IndicatorValuePoint[], indicator: EffectiveIndicator) {
  if (indicator.source !== 'backtest' || indicator.effectivenessScore == null) {
    return values;
  }
  const reliability = clamp(indicator.effectivenessScore, 0.25, 1);
  return values.map((point) => ({
    ...point,
    score: point.score == null ? null : round(clamp(point.score * reliability, -1, 1)),
  }));
}

function parseParams(setting?: IndicatorSetting): Record<string, unknown> {
  if (!setting) {
    return {};
  }
  return {
    ...readJsonObject(setting.defaultParamsJson),
    ...readJsonObject(setting.paramsJson),
  };
}

function readJsonObject(value?: string | null): Record<string, unknown> {
  if (!value) {
    return {};
  }
  try {
    const parsed = JSON.parse(value);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

function intParam(params: Record<string, unknown>, key: string, fallback: number) {
  const value = params[key];
  if (typeof value === 'number' && Number.isFinite(value)) {
    return Math.max(1, Math.round(value));
  }
  if (typeof value === 'string' && value.trim()) {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? Math.max(1, Math.round(parsed)) : fallback;
  }
  return fallback;
}

function numberParam(params: Record<string, unknown>, key: string, fallback: number) {
  const value = params[key];
  if (typeof value === 'number' && Number.isFinite(value)) {
    return value;
  }
  if (typeof value === 'string' && value.trim()) {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : fallback;
  }
  return fallback;
}

function smaSeries(values: number[], period: number): Array<number | null> {
  let sum = 0;
  return values.map((value, index) => {
    sum += value;
    if (index >= period) {
      sum -= values[index - period];
    }
    return index + 1 >= period ? sum / period : null;
  });
}

function emaSeries(values: number[], period: number): Array<number | null> {
  const result: Array<number | null> = [];
  const multiplier = 2 / (period + 1);
  let ema: number | null = null;
  values.forEach((value, index) => {
    if (index + 1 < period) {
      result.push(null);
      return;
    }
    if (ema == null) {
      ema = average(values.slice(index + 1 - period, index + 1));
    } else {
      ema = (value - ema) * multiplier + ema;
    }
    result.push(ema);
  });
  return result;
}

function emaSeriesFromNullable(values: Array<number | null>, period: number): Array<number | null> {
  const result: Array<number | null> = [];
  const compact: number[] = [];
  const compactEma: number[] = [];
  const multiplier = 2 / (period + 1);
  let ema: number | null = null;

  values.forEach((value) => {
    if (value == null) {
      result.push(null);
      return;
    }
    compact.push(value);
    if (compact.length < period) {
      compactEma.push(Number.NaN);
      result.push(null);
      return;
    }
    if (ema == null) {
      ema = average(compact.slice(compact.length - period));
    } else {
      ema = (value - ema) * multiplier + ema;
    }
    compactEma.push(ema);
    result.push(ema);
  });

  return result.map((value, index) => (Number.isNaN(compactEma[index]) ? null : value));
}

function calculateRsi(closes: number[], index: number, period: number): number | null {
  if (index < period) {
    return null;
  }
  let gain = 0;
  let loss = 0;
  for (let cursor = index + 1 - period; cursor <= index; cursor += 1) {
    const change = closes[cursor] - closes[cursor - 1];
    if (change >= 0) {
      gain += change;
    } else {
      loss -= change;
    }
  }
  if (gain + loss === 0) {
    return 50;
  }
  if (loss === 0) {
    return 100;
  }
  const rs = gain / loss;
  return 100 - 100 / (1 + rs);
}

function rocAt(values: number[], index: number, period: number): number | null {
  if (index < period) {
    return null;
  }
  const previous = values[index - period];
  if (previous === 0) {
    return null;
  }
  return (values[index] - previous) / previous;
}

function trueRange(point: PreparedCandle, previousClose: number) {
  return Math.max(point.high - point.low, Math.abs(point.high - previousClose), Math.abs(point.low - previousClose));
}

function average(values: number[]) {
  const finite = values.filter((value) => Number.isFinite(value));
  if (finite.length === 0) {
    return 0;
  }
  return finite.reduce((sum, value) => sum + value, 0) / finite.length;
}

function standardDeviation(values: number[], mean: number) {
  return Math.sqrt(average(values.map((value) => Math.pow(value - mean, 2))));
}

function lastValuePoint(values: IndicatorValuePoint[]) {
  for (let index = values.length - 1; index >= 0; index -= 1) {
    const value = values[index];
    if (value.value != null || value.score != null) {
      return value;
    }
  }
  return null;
}

function fadeColor(color: string) {
  return `${color}99`;
}

function normalizeCode(value?: string | null) {
  return (value ?? '').trim().toUpperCase();
}

function nullToZero(value?: number | null) {
  return value == null || Number.isNaN(value) ? 0 : value;
}

function clamp(value: number, min: number, max: number) {
  return Math.max(min, Math.min(max, value));
}

function round(value: number) {
  return Math.round(value * 10000) / 10000;
}

function formatPercentValue(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  return `${(value * 100).toLocaleString(undefined, { maximumFractionDigits: 1 })}%`;
}

function formatSignedDecimal(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString(undefined, { maximumFractionDigits: 2 })}`;
}

function formatChartTickKst(time: Time, tickMarkType: TickMarkType) {
  const parts = chartTimePartsKst(time);
  if (!parts) {
    return null;
  }
  switch (tickMarkType) {
    case TickMarkType.Year:
      return parts.year;
    case TickMarkType.Month:
      return `${parts.month}월`;
    case TickMarkType.DayOfMonth:
      return `${parts.month}/${parts.day}`;
    case TickMarkType.TimeWithSeconds:
      return `${parts.hour}:${parts.minute}:${parts.second}`;
    case TickMarkType.Time:
    default:
      return `${parts.hour}:${parts.minute}`;
  }
}

function formatChartTimeKst(time: Time, interval: string) {
  const parts = chartTimePartsKst(time);
  if (!parts) {
    return '';
  }
  const date = `${parts.year}.${parts.month}.${parts.day}`;
  if (!isIntradayInterval(interval)) {
    return `${date} KST`;
  }
  return `${date} ${parts.hour}:${parts.minute} KST`;
}

function chartTimePartsKst(time: Time) {
  const date = chartTimeToDate(time);
  if (!date) {
    return null;
  }
  const entries = KOREA_TIME_PARTS.formatToParts(date).map((part) => [part.type, part.value]);
  const parts = Object.fromEntries(entries) as Partial<Record<Intl.DateTimeFormatPartTypes, string>>;
  const year = parts.year;
  const month = parts.month;
  const day = parts.day;
  const hour = parts.hour;
  const minute = parts.minute;
  const second = parts.second;
  if (!year || !month || !day || !hour || !minute || !second) {
    return null;
  }
  return { year, month, day, hour, minute, second };
}

function chartTimeToDate(time: Time) {
  if (typeof time === 'number') {
    return new Date(time * 1000);
  }
  if (typeof time === 'string') {
    const date = new Date(time);
    return Number.isNaN(date.getTime()) ? null : date;
  }
  return new Date(Date.UTC(time.year, time.month - 1, time.day));
}

function toChartTime(value: string): Time | null {
  const date = new Date(value);
  const timestamp = date.getTime();
  if (Number.isNaN(timestamp)) {
    return null;
  }
  return Math.floor(timestamp / 1000) as UTCTimestamp;
}

function chartTimeKey(time: Time) {
  if (typeof time === 'number') {
    return time;
  }
  if (typeof time === 'string') {
    return new Date(time).getTime() / 1000;
  }
  return Date.UTC(time.year, time.month - 1, time.day) / 1000;
}

function isFiniteNumber(value?: number | null): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

function activeAveragePrice(position?: AssetPosition | null) {
  if (!position?.hasPosition || !isFiniteNumber(position.averagePrice) || position.averagePrice <= 0) {
    return null;
  }
  return position.averagePrice;
}

function isIntradayInterval(value: string) {
  return value.endsWith('m') || value.endsWith('h') || value === '60';
}

function formatPrice(value?: number | null, currency?: string | null) {
  if (value == null || Number.isNaN(value)) {
    return '-';
  }
  const absolute = Math.abs(value);
  const maximumFractionDigits = currency === 'KRW' || absolute >= 1000 ? 0 : absolute >= 100 ? 2 : absolute >= 1 ? 3 : 4;
  const formatted = value.toLocaleString(undefined, { maximumFractionDigits });
  return currency ? `${currency} ${formatted}` : formatted;
}
