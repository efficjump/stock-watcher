/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_APORTAL_WIDGET_BASE_URL?: string;
  readonly VITE_APORTAL_WIDGET_API_TOKEN?: string;
  readonly VITE_APORTAL_WIDGET_CHATBOT_ID?: string;
  readonly VITE_APORTAL_WIDGET_CHAT_MODE?: string;
  readonly VITE_APORTAL_WIDGET_TITLE?: string;
  readonly VITE_APORTAL_WIDGET_PRIMARY_COLOR?: string;
  readonly VITE_APORTAL_WIDGET_POSITION?: string;
  readonly VITE_APORTAL_WIDGET_OPEN?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}

interface Window {
  __STOCK_WATCHER_APORTAL_WIDGET__?: {
    baseUrl?: string;
    apiToken?: string;
    chatbotId?: string;
    chatMode?: string;
    theme?: string;
    position?: string;
    title?: string;
    primaryColor?: string;
    zIndex?: number;
    open?: boolean;
  };
  AportalChatbotWidget?: {
    mount: (config: {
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
    }) => { ready?: Promise<unknown>; unmount?: () => void };
    unmount?: () => void;
  };
}
