export const DEFAULT_CHART_RANGE = '5d';
export const DEFAULT_CHART_INTERVAL = '1m';

export const CHART_RANGES = [
  { value: '1d', label: '1일' },
  { value: '3d', label: '3일' },
  { value: '5d', label: '5일' },
  { value: '1mo', label: '1개월' },
  { value: '3mo', label: '3개월' },
  { value: '6mo', label: '6개월' },
  { value: '1y', label: '1년' },
  { value: '2y', label: '2년' },
  { value: '5y', label: '5년' },
  { value: 'max', label: '전체' },
] as const;

export const CHART_INTERVALS = [
  { value: '1m', label: '1분' },
  { value: '5m', label: '5분' },
  { value: '15m', label: '15분' },
  { value: '30m', label: '30분' },
  { value: '60m', label: '60분' },
  { value: '1d', label: '1일' },
  { value: '1wk', label: '1주' },
] as const;

export function isChartRange(value?: string | null): value is (typeof CHART_RANGES)[number]['value'] {
  return CHART_RANGES.some((option) => option.value === value);
}

export function isChartInterval(value?: string | null): value is (typeof CHART_INTERVALS)[number]['value'] {
  return CHART_INTERVALS.some((option) => option.value === value);
}

export function chartRangeLabel(value?: string | null) {
  return CHART_RANGES.find((option) => option.value === value)?.label ?? value ?? '-';
}

export function chartIntervalLabel(value?: string | null) {
  return CHART_INTERVALS.find((option) => option.value === value)?.label ?? value ?? '-';
}
