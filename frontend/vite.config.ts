import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

const DEFAULT_DEV_API_TARGET = 'http://localhost:30080';
const DEFAULT_DEV_PORT = 30000;

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '');
  const devApiTarget = env.VITE_DEV_API_TARGET || env.DEV_API_TARGET || DEFAULT_DEV_API_TARGET;
  const requestedDevPort = Number(env.VITE_DEV_PORT || DEFAULT_DEV_PORT);
  const devPort = Number.isFinite(requestedDevPort) ? requestedDevPort : DEFAULT_DEV_PORT;

  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: devPort,
      strictPort: true,
      proxy: {
        '/api': devApiTarget,
        '/ws': {
          target: toWebSocketTarget(devApiTarget),
          ws: true,
        },
      },
    },
  };
});

function toWebSocketTarget(target: string) {
  return target.replace(/^http/i, 'ws');
}
