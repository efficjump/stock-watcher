import { Client } from '@stomp/stompjs';
import type { AnalysisResponse, ThemeResearchRun } from '../types/api';

export type RealtimeStatus = 'connecting' | 'connected' | 'disconnected' | 'error';

function websocketUrl() {
  const configured = import.meta.env.VITE_WS_URL;
  if (configured) {
    return configured;
  }
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${protocol}//${window.location.host}/ws`;
}

export function connectRealtime(
  userId: number,
  onOverview: (analysis: AnalysisResponse) => void,
  onTheme?: (run: ThemeResearchRun) => void,
  onStatus?: (status: RealtimeStatus) => void,
) {
  const client = new Client({
    brokerURL: websocketUrl(),
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
  });

  client.onConnect = () => {
    onStatus?.('connected');
    client.subscribe(`/topic/users/${userId}/overview`, (message) => {
      onOverview(JSON.parse(message.body) as AnalysisResponse);
    });
    if (onTheme) {
      client.subscribe(`/topic/users/${userId}/themes`, (message) => {
        onTheme(JSON.parse(message.body) as ThemeResearchRun);
      });
    }
  };

  client.onDisconnect = () => {
    onStatus?.('disconnected');
  };
  client.onWebSocketClose = () => {
    onStatus?.('disconnected');
  };
  client.onWebSocketError = () => {
    onStatus?.('error');
  };
  client.onStompError = () => {
    onStatus?.('error');
  };

  onStatus?.('connecting');
  client.activate();
  return () => void client.deactivate();
}
