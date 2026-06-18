import type { StockTarget } from '../types/api';

export type StockIdentity = Pick<StockTarget, 'symbol' | 'name' | 'exchangeName'>;
export type SymbolDisplayLookup = ReadonlyMap<string, string>;

export function normalizeSymbol(symbol?: string | null) {
  return symbol?.trim().toUpperCase() ?? '';
}

export function stockDisplayName(stock?: StockIdentity | null, fallback = '종목 미선택') {
  return cleanText(stock?.name) ?? cleanText(stock?.symbol) ?? fallback;
}

export function stockSecondaryLabel(stock?: StockIdentity | null, fallback = '') {
  return cleanText(stock?.exchangeName) ?? fallback;
}

export function buildSymbolDisplayLookup(stocks: StockIdentity[]) {
  const entries = stocks.flatMap((stock) => {
    const key = normalizeSymbol(stock.symbol);
    const displayName = stockDisplayName(stock, '');
    return key && displayName ? ([[key, displayName]] as const) : [];
  });
  return new Map(entries);
}

export function symbolDisplayName(
  symbol?: string | null,
  lookup?: SymbolDisplayLookup,
  fallback = '-',
) {
  const key = normalizeSymbol(symbol);
  if (!key) {
    return fallback;
  }
  return lookup?.get(key) ?? cleanText(symbol) ?? fallback;
}

export function symbolDisplayText(text?: string | null, lookup?: SymbolDisplayLookup) {
  const value = cleanText(text);
  if (!value || !lookup?.size) {
    return value ?? '';
  }
  return Array.from(lookup.entries()).reduce((next, [symbol, displayName]) => {
    if (!symbol || symbol.length <= 2 || !displayName || symbol === displayName) {
      return next;
    }
    return next.replace(new RegExp(escapeRegExp(symbol), 'gi'), displayName);
  }, value);
}

function cleanText(value?: string | null) {
  const trimmed = value?.trim();
  return trimmed ? trimmed : undefined;
}

function escapeRegExp(value: string) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}
