[English](README.md) | **한국어**

# Stock Watcher

Stock Watcher는 실시간 관심 종목, 기술 신호, 테마 조사, 백테스트, 포트폴리오 리밸런싱을 한곳에서 다루는 풀스택 투자 분석 대시보드입니다. Spring Boot API, React 대시보드, MariaDB, WebSocket 갱신, 선택적 LLM 호환 엔드포인트를 재현 가능한 Docker Compose 스택으로 묶었습니다.

> 이 프로젝트는 투자 결정을 자동화하지 않습니다. 시장 데이터, 기술 지표, 경보, 포트폴리오 맥락을 정리해 더 분명한 근거와 함께 결정을 검토할 수 있도록 돕습니다.

## 미리 보기

![Stock Watcher 거래 대시보드](docs/assets/stock-watcher-trading-dashboard.png)

## 핵심 기능

- 사용자별 관심 종목, 지표 설정, 경보, 테마, 포지션, 거래 기록, 투자 메모
- Yahoo Chart API 기반 캔들 수집, 공급자 대체 경로, 공급자 상태 추적
- RSI, RSA, SMA/EMA Cross, MACD, Bollinger Bands, Stochastic, ATR, ADX, OBV, Momentum, ROC, CCI, Williams %R, MFI, VWAP, Donchian 채널
- 종목별 동적 지표 활성화, 가중치, JSON 매개변수
- WebSocket 실시간 분석 갱신과 경보 동작 대기열
- 학습·검증 분할 백테스트, walk-forward 점수, 전략 가중치 조정 제안
- 선택적 LLM 호환 분석 브리핑, 메모 검토, 테마 후보 조사
- 현금, 목표 배분, 현재 보유량, 신호 점수 기반 포트폴리오 노출과 리밸런싱 제안

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| 백엔드 | Java 21, Spring Boot 3, Spring Security, Spring Data JPA, WebSocket, Actuator |
| 프런트엔드 | React 18, TypeScript, Vite, lightweight-charts, Radix UI, lucide-react |
| 데이터베이스 | MariaDB |
| AI | 선택적 LLM 호환 엔드포인트 |
| 인프라 | Docker Compose, Nginx 역방향 프록시, 컨테이너 검증 |

## 아키텍처

```mermaid
flowchart LR
  Browser["React 대시보드"] --> Nginx["Nginx / 정적 UI"]
  Nginx --> Backend["Spring Boot API"]
  Browser <-->|WebSocket| Backend
  Backend --> MariaDB["MariaDB"]
  Backend --> Market["Yahoo 시장 데이터"]
  Backend --> LLM["LLM 호환 API"]
  Backend --> Webhook["외부 Webhook"]
```

## 기능 구성

- **시장 레이더:** 종목 하나를 등록하면 캔들, 가격, 거래량, 공급자 이벤트, 실시간 분석 상태를 추적합니다.
- **신호 엔진:** 활성 지표가 가중 신호를 제공하고 종합 점수에서 1–5 추천 단계, 신뢰도, 거래 계획 범위, 신호 충돌 메모를 만듭니다.
- **백테스트:** 학습과 검증 구간을 나눠 최근 차트뿐 아니라 표본 밖 가격 움직임과 지표 구성을 비교합니다.
- **전략 조정:** 백테스트 결과에서 종목별 지표 가중치 변경을 제안하며 적용 전에 검토할 수 있습니다.
- **테마 조사:** 테마 관심 목록에 뉴스, 후보 종목, 관련도, 반복 탐지를 모으고 반복 후보를 기본 관심 목록으로 승격할 수 있습니다.
- **포트폴리오 관리:** 포지션, 목표 배분, 거래 실행 기록, 투자 메모를 위험 경보와 리밸런싱 제안에 연결합니다.
- **운영:** 공급자 상태, 이벤트 캘린더, 알림 전달 기록, webhook 발송, 중복 제거 구간을 추적합니다.

## 프로젝트 구조

```text
backend/                 Spring Boot API, JPA 도메인, 분석 서비스
frontend/                Nginx가 제공하는 React 대시보드
docs/assets/             README 화면과 공개 문서 자산
docker-compose.yml       MariaDB + 백엔드 + 프런트엔드 로컬 스택
.env.example             공개 환경 템플릿
```

## 시작하기

### 1. 환경 준비

```bash
cp .env.example .env
```

`.env`에 로컬 DB 자격 증명과 선택적 외부 연동 값을 입력합니다. `.env`는 Git에서 제외됩니다.

### 2. Docker로 실행

```bash
docker compose up --build
```

- UI: <http://localhost:30000>
- 백엔드 API: <http://localhost:30000/api>
- WebSocket: `ws://localhost:30000/ws`
- MariaDB: Docker 네트워크 내부에만 노출

MariaDB 볼륨이 이미 있으면 `.env`의 자격 증명이 볼륨을 처음 만들 때 사용한 값과 같아야 합니다. 새 자격 증명으로 다시 시작하려면 필요한 데이터를 백업한 뒤 `docker compose down -v`로 볼륨을 다시 만드세요.

### 3. LLM 엔드포인트 연결

chat completions 호환 엔드포인트를 사용할 수 있습니다.

```bash
LLM_BASE_URL=http://host.docker.internal:19000 \
LLM_MODEL=your-model \
LLM_API_KEY=your-api-key \
docker compose up --build
```

시작 후 AI 설정 화면에서 DB 기반 설정 `ai.llmBaseUrl`, `ai.llmModel`, `ai.llmApiKey`, `ai.enabled`를 덮어쓸 수 있습니다.

## 로컬 검증

```bash
cd backend
mvn test

cd ../frontend
npm ci
npm run build
```

## 환경 변수

| 이름 | 필수 | 설명 |
| --- | --- | --- |
| `MARIADB_DATABASE` | 예 | Docker Compose가 사용할 DB 이름 |
| `MARIADB_USER` | 예 | 애플리케이션 DB 사용자 |
| `MARIADB_PASSWORD` | 예 | 애플리케이션 DB 비밀번호 |
| `MARIADB_ROOT_PASSWORD` | 예 | MariaDB root 비밀번호 |
| `SERVER_PORT` | 아니요 | 백엔드 컨테이너 포트, 기본값 `30080` |
| `CORS_ALLOWED_ORIGINS` | 아니요 | 허용할 프런트엔드 origin |
| `LLM_BASE_URL` | 아니요 | LLM 호환 엔드포인트 |
| `LLM_MODEL` | 아니요 | LLM 모델 이름 |
| `LLM_API_KEY` | 아니요 | LLM API 키 |
| `APORTAL_WIDGET_*` | 아니요 | 선택적 내장형 assistant widget 설정 |

## 라이선스

[MIT 라이선스](LICENSE)로 배포합니다.

## 면책 조항

교육과 포트폴리오 검토를 위한 프로젝트입니다. 추천은 금융 조언이 아니며 투자 수익을 보장하지 않습니다.
