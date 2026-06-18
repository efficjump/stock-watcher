import { useEffect } from 'react';

type WidgetConfig = {
  baseUrl: string;
  apiToken: string;
  chatbotId: string;
  chatMode?: string;
  theme?: string;
  position?: string;
  title?: string;
  primaryColor?: string;
  zIndex?: number;
  open?: boolean;
};

type PartialWidgetConfig = Partial<WidgetConfig>;

const RUNTIME_CONFIG_PATH = '/aportal-widget-config.json';
const LOADER_MARKER = 'data-stock-watcher-aportal-loader';

const envConfig: PartialWidgetConfig = {
  baseUrl: import.meta.env.VITE_APORTAL_WIDGET_BASE_URL,
  apiToken: import.meta.env.VITE_APORTAL_WIDGET_API_TOKEN,
  chatbotId: import.meta.env.VITE_APORTAL_WIDGET_CHATBOT_ID,
  chatMode: import.meta.env.VITE_APORTAL_WIDGET_CHAT_MODE,
  title: import.meta.env.VITE_APORTAL_WIDGET_TITLE,
  primaryColor: import.meta.env.VITE_APORTAL_WIDGET_PRIMARY_COLOR,
  position: import.meta.env.VITE_APORTAL_WIDGET_POSITION,
  open: parseBoolean(import.meta.env.VITE_APORTAL_WIDGET_OPEN),
};

export function AportalWidget() {
  useEffect(() => {
    let cancelled = false;
    let mounted: { ready?: Promise<unknown>; unmount?: () => void } | null = null;

    const mountWidget = async () => {
      const config = await resolveWidgetConfig();
      if (!config || cancelled) return;

      await loadWidgetLoader(config.baseUrl);
      if (cancelled) return;

      mounted = window.AportalChatbotWidget?.mount({
        baseUrl: config.baseUrl,
        apiToken: config.apiToken,
        chatbotId: config.chatbotId,
        chatMode: config.chatMode ?? 'plan',
        theme: config.theme ?? 'light',
        position: config.position ?? 'right',
        title: config.title ?? 'Stock Watcher AI',
        primaryColor: config.primaryColor ?? '#1D54A3',
        zIndex: config.zIndex,
        open: config.open ?? false,
      }) ?? null;
      await mounted?.ready;
    };

    void mountWidget().catch((error) => {
      console.warn('[Stock Watcher] APortal widget disabled:', error);
    });

    return () => {
      cancelled = true;
      mounted?.unmount?.();
    };
  }, []);

  return null;
}

async function resolveWidgetConfig(): Promise<WidgetConfig | null> {
  const candidates = [
    window.__STOCK_WATCHER_APORTAL_WIDGET__,
    envConfig,
    await fetchRuntimeConfig(),
  ];

  for (const candidate of candidates) {
    const normalized = normalizeConfig(candidate);
    if (normalized) return normalized;
  }

  return null;
}

async function fetchRuntimeConfig(): Promise<PartialWidgetConfig | null> {
  try {
    const response = await fetch(RUNTIME_CONFIG_PATH, { cache: 'no-store' });
    if (!response.ok) return null;
    return (await response.json()) as PartialWidgetConfig;
  } catch {
    return null;
  }
}

function normalizeConfig(config?: PartialWidgetConfig | null): WidgetConfig | null {
  const baseUrl = cleanText(config?.baseUrl);
  const apiToken = cleanText(config?.apiToken);
  const chatbotId = cleanText(config?.chatbotId);

  if (!baseUrl || !apiToken || !chatbotId) {
    return null;
  }

  return {
    baseUrl: normalizeBaseUrl(baseUrl),
    apiToken,
    chatbotId,
    chatMode: cleanText(config?.chatMode),
    theme: cleanText(config?.theme),
    position: cleanText(config?.position),
    title: cleanText(config?.title),
    primaryColor: cleanText(config?.primaryColor),
    zIndex: config?.zIndex,
    open: config?.open,
  };
}

function cleanText(value?: string | null) {
  return typeof value === 'string' && value.trim() ? value.trim() : undefined;
}

function normalizeBaseUrl(value: string) {
  const url = new URL(value, window.location.origin);
  url.pathname = '';
  url.search = '';
  url.hash = '';
  return url.toString().replace(/\/$/, '');
}

function parseBoolean(value?: string) {
  if (!value) return undefined;
  return ['1', 'true', 'y', 'yes', 'on'].includes(value.trim().toLowerCase());
}

function loadWidgetLoader(baseUrl: string) {
  if (window.AportalChatbotWidget) {
    return Promise.resolve();
  }

  const existing = document.querySelector<HTMLScriptElement>(`script[${LOADER_MARKER}="true"]`);
  if (existing) {
    return waitForLoader(existing);
  }

  const script = document.createElement('script');
  script.src = new URL('/widget/chatbot-widget-loader.js', baseUrl).toString();
  script.async = true;
  script.setAttribute(LOADER_MARKER, 'true');
  document.body.appendChild(script);
  return waitForLoader(script);
}

function waitForLoader(script: HTMLScriptElement) {
  return new Promise<void>((resolve, reject) => {
    if (window.AportalChatbotWidget) {
      resolve();
      return;
    }

    script.addEventListener('load', () => resolve(), { once: true });
    script.addEventListener('error', () => reject(new Error('APortal widget loader failed.')), { once: true });
  });
}
