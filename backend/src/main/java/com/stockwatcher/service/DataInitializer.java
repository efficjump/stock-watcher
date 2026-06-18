package com.stockwatcher.service;

import com.stockwatcher.config.AppProperties;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {
    private final IndicatorDefinitionService indicatorDefinitionService;
    private final SystemSettingService systemSettingService;
    private final AppProperties properties;

    public DataInitializer(
            IndicatorDefinitionService indicatorDefinitionService,
            SystemSettingService systemSettingService,
            AppProperties properties
    ) {
        this.indicatorDefinitionService = indicatorDefinitionService;
        this.systemSettingService = systemSettingService;
        this.properties = properties;
    }

    @Override
    public void run(String... args) {
        seedIndicators();
        systemSettingService.seed("ai.enabled", "true", "LLM 분석 설명 사용 여부");
        systemSettingService.seed("ai.llmBaseUrl", properties.getAi().getLlmBaseUrl(), "LLM-compatible base URL");
        systemSettingService.seed("ai.llmModel", properties.getAi().getLlmModel(), "LLM model name");
        systemSettingService.seed("ai.llmApiKey", properties.getAi().getLlmApiKey() == null ? "" : properties.getAi().getLlmApiKey(), "LLM API key. Authorization: Bearer 헤더로 전송됩니다.");
        systemSettingService.seed("analysis.watchBuyScoreThreshold", "0.15", "매수 관심으로 표시할 최소 종합 점수");
        systemSettingService.seed("analysis.buyScoreThreshold", "0.20", "눌림 매수 대기로 전환할 최소 종합 점수");
        systemSettingService.seed("analysis.strongBuyScoreThreshold", "0.55", "지금 매수 우위로 전환할 최소 종합 점수");
        systemSettingService.seed("analysis.watchSellScoreThreshold", "-0.15", "매도 주의로 표시할 최대 종합 점수");
        systemSettingService.seed("analysis.sellScoreThreshold", "-0.20", "매수 보류/비중 축소로 전환할 최대 종합 점수");
        systemSettingService.seed("analysis.strongSellScoreThreshold", "-0.55", "지금 매도 우위로 전환할 최대 종합 점수");
        systemSettingService.seed("analysis.strongSignalConfidenceThreshold", "0.35", "지금 매수/매도 우위 판단에 필요한 최소 신뢰도");
        systemSettingService.seed("analysis.realtimeRange", "5d", "자동 실시간 분석에 사용할 기본 차트 기간");
        systemSettingService.seed("analysis.realtimeInterval", "1m", "자동 실시간 분석에 사용할 기본 봉 간격");
        systemSettingService.seed("market.chartProviderUrls", "Yahoo Chart=" + properties.getMarket().getYahooChartBaseUrl(), "차트 데이터 provider 목록. 줄바꿈/세미콜론으로 name=url 항목을 여러 개 입력하면 순서대로 fallback합니다.");
        systemSettingService.seed("market.koreaAtsChartProviderUrls", "", "한국 종목(.KS/.KQ/6자리)에 우선 사용할 NXT/ATS 차트 provider 목록. Yahoo Chart 응답 호환 URL 또는 {symbol}, {range}, {interval} 템플릿 어댑터 URL을 입력합니다.");
        systemSettingService.seed("alert.priceShockMinPercent", "3.0", "급락/급등 알림을 만들 최소 변동률 절댓값");
        systemSettingService.seed("alert.priceShockSensitivity", "1.0", "최근 분석 이력 표준편차를 반영하는 급락/급등 민감도");
        systemSettingService.seed("notification.enabled", "true", "외부 알림 발송 사용 여부");
        systemSettingService.seed("notification.minSeverity", "warning", "외부 발송할 최소 알림 등급(neutral, positive, warning, danger)");
        systemSettingService.seed("notification.dedupeMinutes", "30", "같은 알림을 같은 채널로 다시 보내지 않을 시간(분)");
        systemSettingService.seed("notification.channelsJson", "[]", "외부 알림 채널 JSON 배열. 예: [{\"name\":\"discord\",\"type\":\"discord\",\"url\":\"https://...\",\"enabled\":true}]");
        systemSettingService.seed("portfolio.availableCash", "0", "리밸런싱 계산에 포함할 사용 가능 현금");
        systemSettingService.seed("rebalance.maxSinglePositionPercent", "35", "자동 목표 비중 계산 시 단일 종목 최대 비중");
        systemSettingService.seed("rebalance.minTradeAmount", "0", "이 금액 미만의 리밸런싱 거래 제안은 유지로 표시");
        systemSettingService.seed("risk.maxSinglePositionPercent", "35", "리스크 알림을 만들 단일 종목 최대 비중");
        systemSettingService.seed("risk.maxThemeExposurePercent", "45", "리스크 알림을 만들 단일 테마 최대 노출 비중");
        systemSettingService.seed("risk.maxCurrencyExposurePercent", "70", "리스크 알림을 만들 단일 통화 최대 노출 비중");
        systemSettingService.seed("risk.stopLossWarningGapPercent", "3", "손절가 근접 알림을 만들 현재가 대비 손절가 거리");
        systemSettingService.seed("data.staleAnalysisMultiplier", "3", "분석 지연 알림 기준. 종목 갱신 주기의 이 배수보다 오래되면 알림");
        systemSettingService.seed("data.maxProviderFailureRatePercent", "35", "시장 데이터 provider 실패율 경고 기준");
        systemSettingService.seed("data.maxProviderLatencyMs", "2500", "시장 데이터 provider 응답 지연 경고 기준(ms)");
        systemSettingService.seed("backtest.defaultStartingCapital", "10000000", "백테스트 시작 자본 기본값");
        systemSettingService.seed("backtest.feeRatePercent", "0", "백테스트 기본 거래 수수료율(%)");
        systemSettingService.seed("backtest.slippageRatePercent", "0", "백테스트 기본 슬리피지율(%)");
        systemSettingService.seed("backtest.benchmarkSymbol", "", "백테스트 벤치마크 심볼. 비워두면 대상 종목 buy-and-hold와 비교");
        systemSettingService.seed("backtest.walkForwardWindows", "4", "백테스트 테스트 구간을 나눌 walk-forward 창 개수");
        systemSettingService.seed("backtest.walkForwardExcessScalePercent", "20", "walk-forward 점수에서 초과수익을 정규화할 기준 폭(%)");
        systemSettingService.seed("strategy.coreEffectivenessThreshold", "0.70", "전략 튜닝에서 핵심 지표로 강화할 효과성 기준");
        systemSettingService.seed("strategy.helperEffectivenessThreshold", "0.58", "전략 튜닝에서 보조 지표로 유지할 효과성 기준");
        systemSettingService.seed("strategy.disableEffectivenessThreshold", "0.42", "전략 튜닝에서 지표 비활성화를 검토할 효과성 기준");
        systemSettingService.seed("strategy.minBacktestSignals", "4", "전략 튜닝에 필요한 최소 테스트 신호 수");
        systemSettingService.seed("strategy.minIndicatorWeight", "0.25", "전략 튜닝이 제안할 최소 지표 가중치");
        systemSettingService.seed("strategy.maxIndicatorWeight", "3.0", "전략 튜닝이 제안할 최대 지표 가중치");
        systemSettingService.seed("research.enabled", "true", "테마 리서치 자동 수집 사용 여부");
        systemSettingService.seed("research.defaultRefreshIntervalSeconds", "900", "테마별 기본 뉴스 수집 주기(초)");
        systemSettingService.seed("research.newsSearchBaseUrl", "https://news.google.com/rss/search", "RSS 검색 공급자 URL");
        systemSettingService.seed("research.newsLocaleParams", "hl=ko&gl=KR&ceid=KR:ko", "뉴스 검색 공급자에 전달할 기본 지역/언어 쿼리 파라미터");
        systemSettingService.seed("research.newsLocaleProfiles", ThemeNewsCollectorService.DEFAULT_NEWS_LOCALE_PROFILES, "외신 확장을 위해 함께 순회할 뉴스 지역/언어 프로필 목록(; 또는 줄바꿈 구분)");
        systemSettingService.seed("research.maxNewsLocaleProfiles", "5", "테마 뉴스 수집 시 순회할 지역/언어 프로필 최대 개수");
        systemSettingService.seed("research.newsQuerySuffix", "when:7d", "뉴스 검색어에 덧붙일 최신성 필터");
        systemSettingService.seed("research.maxExpandedSearchQueries", "8", "LLM이 확장한 글로벌 검색어 중 수집에 사용할 최대 개수");
        systemSettingService.seed("research.maxAiSearchQueries", "6", "테마별 글로벌 검색어 생성을 위해 LLM에 요청할 최대 개수");
        systemSettingService.seed("research.maxArticlesPerQuery", "8", "검색어 하나당 최대 기사 수");
        systemSettingService.seed("research.maxRegisteredStockQueries", "20", "테마 수집 시 함께 검색할 등록 종목 수");
        systemSettingService.seed("research.maxCandidateSymbols", "40", "뉴스와 LLM에서 검증할 후보 심볼 최대 개수");
        systemSettingService.seed("research.maxAiSummaryArticles", "24", "테마 요약과 후보 발굴에 전달할 최신 기사 최대 개수");
        systemSettingService.seed("research.maxArticleImpactAnalysis", "24", "호재/악재 영향 점수를 산출할 최신 기사 최대 개수");
        systemSettingService.seed("research.articleImpactBatchSize", "3", "LLM 기사 영향 분류 1회 호출당 기사 수");
    }

    private void seedIndicators() {
        indicatorDefinitionService.seed("ADAPTIVE_SURGE", "Adaptive Surge", "EVENT", "최근 변동 분포 대비 급등/급락, 거래량, 돌파 지속성을 함께 평가합니다.", "{\"lookback\":80,\"confirmationLookback\":10,\"minSamples\":24,\"volumeLookback\":40,\"sensitivity\":2.4,\"volumeWeight\":0.18,\"breakoutWeight\":0.26,\"continuationWeight\":0.18,\"reversalPenalty\":0.35,\"confirmationFloor\":0.25,\"unconfirmedSessionWeight\":0.12,\"extremeMoveScoreFloor\":0.85,\"defaultWeight\":5.0}");
        indicatorDefinitionService.seed("RSI", "RSI", "MOMENTUM", "상대강도지수로 과매수/과매도 구간을 판단합니다.", "{\"period\":14,\"oversold\":30,\"overbought\":70}");
        indicatorDefinitionService.seed("RSA", "RSA", "MOMENTUM", "단기 상대강도 변화가 장기 흐름 대비 가속되는지 평가합니다.", "{\"shortPeriod\":7,\"longPeriod\":28}");
        indicatorDefinitionService.seed("SMA_CROSS", "SMA Cross", "TREND", "단순이동평균 단기/장기 교차로 추세를 판단합니다.", "{\"shortPeriod\":20,\"longPeriod\":50}");
        indicatorDefinitionService.seed("EMA_CROSS", "EMA Cross", "TREND", "지수이동평균 단기/장기 교차로 민감한 추세 변화를 판단합니다.", "{\"shortPeriod\":12,\"longPeriod\":26}");
        indicatorDefinitionService.seed("MACD", "MACD", "TREND", "MACD 히스토그램으로 추세 전환과 가속을 판단합니다.", "{\"fast\":12,\"slow\":26,\"signal\":9}");
        indicatorDefinitionService.seed("BOLLINGER", "Bollinger Bands", "VOLATILITY", "가격의 밴드 이탈과 평균회귀 가능성을 판단합니다.", "{\"period\":20,\"deviation\":2.0}");
        indicatorDefinitionService.seed("STOCHASTIC", "Stochastic", "MOMENTUM", "고가/저가 범위 내 현재 가격 위치로 단기 과열을 판단합니다.", "{\"period\":14,\"oversold\":20,\"overbought\":80}");
        indicatorDefinitionService.seed("ATR", "ATR Efficiency", "VOLATILITY", "ATR 변동성 대비 가격 이동 효율을 판단합니다.", "{\"period\":14}");
        indicatorDefinitionService.seed("ADX", "ADX", "TREND", "추세 강도와 방향성을 함께 평가합니다.", "{\"period\":14}");
        indicatorDefinitionService.seed("OBV", "OBV", "VOLUME", "누적 거래량 흐름으로 수급 방향을 판단합니다.", "{\"lookback\":14}");
        indicatorDefinitionService.seed("MOMENTUM", "Momentum", "MOMENTUM", "지정 기간의 순수 가격 모멘텀을 평가합니다.", "{\"period\":10}");
        indicatorDefinitionService.seed("ROC", "ROC", "MOMENTUM", "가격 변화 속도를 평가합니다.", "{\"period\":12}");
        indicatorDefinitionService.seed("CCI", "CCI", "MOMENTUM", "전형가격의 평균 대비 이탈 정도를 평가합니다.", "{\"period\":20}");
        indicatorDefinitionService.seed("WILLIAMS_R", "Williams %R", "MOMENTUM", "단기 고저 범위 내 가격 위치를 평가합니다.", "{\"period\":14}");
        indicatorDefinitionService.seed("MFI", "MFI", "VOLUME", "가격과 거래량을 함께 반영한 과열도를 평가합니다.", "{\"period\":14}");
        indicatorDefinitionService.seed("VWAP_DEVIATION", "VWAP Deviation", "VOLUME", "VWAP 대비 가격 이격을 평가합니다.", "{\"period\":30}");
        indicatorDefinitionService.seed("DONCHIAN", "Donchian Channel", "TREND", "채널 돌파와 채널 내 위치로 추세를 평가합니다.", "{\"period\":20}");
    }
}
