**English** | [한국어](README.ko.md)

# Stock Watcher

Stock Watcher is a full-stack investment analysis dashboard for real-time watchlists, technical signals, theme research, backtesting, and portfolio rebalancing. It combines a Spring Boot API, React dashboard, MariaDB, WebSocket updates, and an optional LLM-compatible endpoint into a reproducible Docker Compose stack.

> This project does not automate investment decisions. It organizes market data, technical indicators, alerts, and portfolio context so that decisions can be reviewed with a clearer evidence trail.

## Preview

![Stock Watcher trading dashboard](docs/assets/stock-watcher-trading-dashboard.png)

## Portfolio Highlights

- User-scoped watchlists, indicator settings, alerts, themes, portfolio positions, trade logs, and investment memos
- Market candle ingestion through Yahoo Chart API with provider fallback and provider status tracking
- Technical signal engine covering RSI, RSA, SMA/EMA Cross, MACD, Bollinger Bands, Stochastic, ATR, ADX, OBV, Momentum, ROC, CCI, Williams %R, MFI, VWAP, and Donchian channels
- Dynamic per-symbol indicator enablement, weights, and JSON parameters
- WebSocket-powered real-time analysis updates and alert action queues
- Train/test split backtesting, walk-forward scoring, and strategy weight tuning proposals
- Optional LLM-compatible analysis briefs, memo review, and theme candidate research
- Portfolio exposure tracking and rebalance proposals based on cash, target allocation, current holdings, and signal scores

## Tech Stack

| Area | Stack |
| --- | --- |
| Backend | Java 21, Spring Boot 3, Spring Security, Spring Data JPA, WebSocket, Actuator |
| Frontend | React 18, TypeScript, Vite, lightweight-charts, Radix UI, lucide-react |
| Database | MariaDB |
| AI | Optional LLM-compatible endpoint |
| Infra | Docker Compose, Nginx reverse proxy, containerized verification |

## Architecture

```mermaid
flowchart LR
  Browser["React Dashboard"] --> Nginx["Nginx / Static UI"]
  Nginx --> Backend["Spring Boot API"]
  Browser <-->|WebSocket| Backend
  Backend --> MariaDB["MariaDB"]
  Backend --> Market["Yahoo Market Data"]
  Backend --> LLM["LLM-compatible API"]
  Backend --> Webhook["External Webhooks"]
```

## Main Features

### Market Radar

Add a symbol once and the app tracks candles, prices, volume, provider events, and live analysis state.

### Signal Engine

Each enabled indicator contributes a weighted signal. The combined score produces a 1-5 recommendation level, confidence, trade plan ranges, and signal conflict notes.

### Backtesting

Backtests separate training and validation windows so an indicator mix can be compared against out-of-sample price movement instead of only recent chart behavior.

### Strategy Tuning

The app can propose per-symbol indicator weight changes from backtest results. Suggested changes are reviewable before they are applied.

### Theme Research

Theme watchlists collect news, candidate symbols, theme relevance, and repeated detections. Repeatedly surfaced candidates can be promoted into the main watchlist.

### Portfolio Control

Positions, target allocations, trade execution logs, and investment memos are connected to risk alerts and rebalance suggestions.

### Operations

The operations view tracks provider health, event calendars, notification delivery history, webhook dispatches, and dedupe windows.

## Project Layout

```text
backend/                 Spring Boot API, JPA domain, analysis services
frontend/                React dashboard served by Nginx
docs/assets/             README screenshots and public documentation assets
docker-compose.yml       MariaDB + backend + frontend local stack
.env.example             Public environment template
```

## Getting Started

### 1. Prepare Environment

```bash
cp .env.example .env
```

Update `.env` with local database credentials and optional external integration values. The `.env` file is ignored by Git.

### 2. Run With Docker

```bash
docker compose up --build
```

- UI: <http://localhost:30000>
- Backend API: <http://localhost:30000/api>
- WebSocket: `ws://localhost:30000/ws`
- MariaDB: exposed only inside the Docker network

If a MariaDB volume already exists, the database credentials in `.env` must match the credentials used when that volume was first initialized. To restart with new credentials, back up any data you need and recreate the volume with `docker compose down -v`.

### 3. Connect An LLM Endpoint

Any LLM-compatible chat completions endpoint can be used.

```bash
LLM_BASE_URL=http://host.docker.internal:19000 \
LLM_MODEL=your-model \
LLM_API_KEY=your-api-key \
docker compose up --build
```

After startup, the AI settings screen can override `ai.llmBaseUrl`, `ai.llmModel`, `ai.llmApiKey`, and `ai.enabled` from the database-backed settings table.

## Local Verification

```bash
cd backend
mvn test
```

```bash
cd frontend
npm ci
npm run build
```

## Environment Variables

| Name | Required | Description |
| --- | --- | --- |
| `MARIADB_DATABASE` | Yes | MariaDB database name used by Docker Compose |
| `MARIADB_USER` | Yes | Application database user |
| `MARIADB_PASSWORD` | Yes | Application database password |
| `MARIADB_ROOT_PASSWORD` | Yes | MariaDB root password |
| `SERVER_PORT` | No | Backend container port, defaults to `30080` |
| `CORS_ALLOWED_ORIGINS` | No | Allowed frontend origins |
| `LLM_BASE_URL` | No | LLM-compatible endpoint |
| `LLM_MODEL` | No | LLM model name |
| `LLM_API_KEY` | No | LLM API key |
| `APORTAL_WIDGET_*` | No | Optional embedded assistant widget configuration |

## License

This project is released under the MIT License. See [LICENSE](LICENSE) for details.

## Disclaimer

This project is for education and portfolio review. Its recommendations are not financial advice and do not guarantee investment returns.
