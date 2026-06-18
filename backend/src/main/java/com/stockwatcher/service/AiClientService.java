package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.config.AppProperties;
import com.stockwatcher.domain.InvestmentMemo;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.dto.AssetPositionInsightDto;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.IndicatorMetricDto;
import com.stockwatcher.dto.StrategyTuningItemDto;
import com.stockwatcher.dto.ThemeNewsItemDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

@Service
public class AiClientService {
    private static final Logger log = LoggerFactory.getLogger(AiClientService.class);
    private static final TypeReference<ThemeAiResearchResult> THEME_RESEARCH_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<ThemeArticleImpactResult> ARTICLE_IMPACT_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ThemeArticleImpact>> ARTICLE_IMPACT_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> SEARCH_QUERY_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<MarketEventCandidate>> MARKET_EVENT_LIST_TYPE = new TypeReference<>() {
    };

    private final AppProperties properties;
    private final SystemSettingService settings;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AiClientService(
            AppProperties properties,
            SystemSettingService settings,
            RestClient restClient,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.settings = settings;
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    public String explainAnalysis(
            StockTarget target,
            List<CandleDto> candles,
            RecommendationResult result,
            AssetPositionInsightDto assetInsight
    ) {
        if (!enabled()) {
            return null;
        }
        String recentCandles = recentCandles(candles);
        String indicatorSummary = result.indicators().stream()
                .map(signal -> "%s=%s(score %.2f)".formatted(signal.code(), signal.recommendation(), signal.score()))
                .reduce((left, right) -> left + ", " + right)
                .orElse("none");

        String prompt = """
                당신은 실시간 주식 분석 보조 AI입니다. 투자 조언을 단정하지 말고, 제공된 기술 지표와 가격 흐름을 근거로 매수/매도 판단을 돕는 한국어 투자 브리프를 작성하세요.
                과도한 확신, 근거 없는 뉴스 추정, 가격 보장 표현은 금지합니다. 가격 흐름과 지표가 충돌하면 보수적으로 해석하세요.
                종목: %s
                최근 캔들: %s
                시스템 종합 의견: %s 단계 %d, 점수 %.4f, 신뢰도 %.4f
                지표 요약: %s
                보유 자산 상태: %s

                출력 형식은 아래 제목을 그대로 사용하고 각 항목은 한 문장으로 간결하게 작성하세요.
                핵심 판단: 지금 행동을 매수, 대기, 축소, 매도 중 하나로 요약
                매수 조건: 진입을 고려할 수 있는 확인 조건
                매도 조건: 평균단가, 손익, 손절/익절 기준을 고려한 축소/매도 조건
                반대 시나리오: 현재 판단이 틀릴 수 있는 가장 중요한 경우
                리스크 체크: 추가매수, 손절, 보유 유지 전 반드시 확인할 위험
                """.formatted(
                target.getSymbol(),
                recentCandles,
                result.action().name(),
                result.level(),
                result.signalScore(),
                result.confidence(),
                indicatorSummary,
                assetSummary(assetInsight)
        );
        return chat(prompt);
    }

    public List<String> expandThemeSearchQueries(
            String themeName,
            String query,
            List<StockTarget> registeredTargets
    ) {
        if (!enabled()) {
            return List.of();
        }
        int maxQueries = intSetting("research.maxAiSearchQueries", 6, 0, 20);
        if (maxQueries <= 0) {
            return List.of();
        }
        String prompt = """
                당신은 글로벌 금융 뉴스 검색 전략가입니다.
                테마 리서치가 한국 언론에 갇히지 않도록, Google News RSS q 파라미터에 넣을 검색어를 생성하세요.
                검색어는 한국어 원문 반복보다 영어권 외신에서 실제로 쓰는 산업명, 제품명, 기업명, 티커 조합을 우선하세요.
                특정 언론사명, site: 제한, 날짜 필터, when: 필터, 투자 의견 문장은 넣지 마세요.
                각 검색어는 2~8개 단어의 짧은 문자열이어야 하며, 중복 의미는 합치세요.

                테마명: %s
                기본 검색어: %s
                등록 종목: %s
                최대 검색어 수: %d

                JSON 배열만 출력하세요.
                """.formatted(themeName, query, registeredTargetSummary(registeredTargets), maxQueries);
        String response = chat(prompt, 900);
        if (response == null || response.startsWith("AI 연결 실패") || response.startsWith("AI 설정") || response.startsWith("AI 응답")) {
            return List.of();
        }
        try {
            return normalizeSearchQueries(readSearchQueryArray(response), themeName, query, maxQueries);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    public String recommendBacktest(StockTarget target, List<IndicatorMetricDto> metrics, String strategySummary) {
        if (!enabled()) {
            return null;
        }
        String metricSummary = metrics.stream()
                .map(metric -> "%s train=%.2f test=%.2f signals=%d/%d".formatted(
                        metric.code(),
                        nullToZero(metric.trainAccuracy()),
                        nullToZero(metric.testAccuracy()),
                        metric.trainSignals(),
                        metric.testSignals()
                ))
                .reduce((left, right) -> left + "; " + right)
                .orElse("no metrics");

        String prompt = """
                특정 종목의 학습/테스트 기간별 기술 지표 정확도입니다. 과최적화 위험을 피하면서 어떤 지표 조합을 우선 사용해야 하는지 한국어로 추천하세요.
                종목: %s
                전략 결과: %s
                지표 성능: %s

                답변에는 추천 지표, 제외/주의 지표, 다음 테스트 제안을 포함하세요.
                """.formatted(target.getSymbol(), strategySummary, metricSummary);
        return chat(prompt);
    }

    public String recommendStrategyTuning(
            StockTarget target,
            List<IndicatorMetricDto> metrics,
            List<StrategyTuningItemDto> recommendations
    ) {
        if (!enabled()) {
            return null;
        }
        String metricSummary = metrics.stream()
                .map(metric -> "%s test=%.2f stability=%.2f effectiveness=%.2f signals=%d verdict=%s".formatted(
                        metric.code(),
                        nullToZero(metric.testAccuracy()),
                        nullToZero(metric.stabilityScore()),
                        nullToZero(metric.effectivenessScore()),
                        metric.testSignals(),
                        nullToEmpty(metric.verdict())
                ))
                .reduce((left, right) -> left + "; " + right)
                .orElse("no metrics");
        String recommendationSummary = recommendations.stream()
                .map(item -> "%s %s %.2f->%.2f enabled=%s->%s".formatted(
                        item.indicatorCode(),
                        item.action(),
                        item.currentWeight(),
                        item.suggestedWeight(),
                        item.currentEnabled(),
                        item.suggestedEnabled()
                ))
                .reduce((left, right) -> left + "; " + right)
                .orElse("no recommendations");
        String prompt = """
                백테스트 결과를 바탕으로 종목별 기술 지표 설정을 튜닝하려고 합니다.
                과최적화 위험을 경고하고, 적용해도 되는 변경과 보류할 변경을 나눠 한국어로 짧게 설명하세요.
                특정 수익을 보장하지 말고, 다음 검증 기간 제안을 포함하세요.

                종목: %s
                지표 성능: %s
                시스템 튜닝 제안: %s
                """.formatted(target.getSymbol(), metricSummary, recommendationSummary);
        return chat(prompt, 1100);
    }

    public List<MarketEventCandidate> extractMarketEvents(
            StockTarget target,
            List<ThemeNewsItemDto> articles,
            List<InvestmentMemo> memos
    ) {
        if (!enabled() || (articles.isEmpty() && memos.isEmpty())) {
            return List.of();
        }
        String prompt = """
                당신은 투자 이벤트 캘린더를 정리하는 리서치 AI입니다.
                아래 뉴스 제목/요약과 투자 메모에 명시된 일정만 추출하세요. 날짜가 불명확하면 eventAt은 null로 두세요.
                실적, 배당, 공시, 규제, 제품 발표, 락업해제, 리밸런싱, 거시 이벤트처럼 매매 판단에 영향을 줄 수 있는 항목만 포함하세요.
                확인되지 않은 사실을 만들지 말고, 원문에 없는 날짜를 추정하지 마세요.

                종목: %s %s
                뉴스:
                %s

                메모:
                %s

                아래 JSON만 출력하세요.
                {
                  "events": [
                    {
                      "title": "이벤트 제목",
                      "category": "EARNINGS",
                      "tone": "warning",
                      "impactScore": 0.0,
                      "eventAt": "2026-06-30T00:00:00Z",
                      "sourceUrl": "https://example.com",
                      "source": "출처"
                    }
                  ]
                }
                """.formatted(
                target.getSymbol(),
                target.getName() == null ? "" : target.getName(),
                compactNewsItems(articles),
                compactMemos(memos)
        );
        String response = chat(prompt, 1600);
        if (response == null || response.startsWith("AI 연결 실패") || response.startsWith("AI 설정") || response.startsWith("AI 응답")) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(extractJsonValue(response));
            JsonNode eventsNode = root.isArray() ? root : firstArray(root, "events", "items", "calendar");
            if (eventsNode == null || !eventsNode.isArray()) {
                return List.of();
            }
            List<MarketEventCandidate> parsed = objectMapper.convertValue(eventsNode, MARKET_EVENT_LIST_TYPE);
            return safeList(parsed).stream()
                    .map(event -> new MarketEventCandidate(
                            event.title(),
                            event.category(),
                            event.tone(),
                            clampNullable(event.impactScore(), -1, 1),
                            event.eventAt(),
                            event.sourceUrl(),
                            event.source(),
                            "AI"
                    ))
                    .toList();
        } catch (Exception ignored) {
            return List.of();
        }
    }

    public String reviewInvestmentDecision(InvestmentMemo memo, BigDecimal actualPrice) {
        if (!enabled()) {
            return null;
        }
        String prompt = """
                사용자가 기록한 투자 결정의 사후 복기를 한국어로 작성하세요.
                사용자를 비난하지 말고, 원래 가설/무효화 조건/결과/다음 개선점을 분리해 짧게 정리하세요.
                수익 보장 표현은 금지하고, 다음 결정에서 확인할 체크포인트를 포함하세요.

                종목: %s
                결정: %s
                제목: %s
                메모: %s
                예정 가격: %s
                예정 수량: %s
                현재 가격: %s
                결과: %s%%
                """.formatted(
                memo.getStockTarget().getSymbol(),
                nullToEmpty(memo.getDecisionAction()),
                memo.getTitle(),
                nullToEmpty(memo.getBody()),
                memo.getPlannedPrice(),
                memo.getPlannedQuantity(),
                actualPrice,
                memo.getOutcomePercent()
        );
        return chat(prompt, 1000);
    }

    public ThemeAiResearchResult analyzeThemeResearch(
            String themeName,
            String query,
            List<ThemeNewsArticle> articles,
            List<StockTarget> registeredTargets,
            int maxCandidates
    ) {
        if (!enabled() || articles.isEmpty()) {
            return null;
        }
        String registered = registeredTargetSummary(registeredTargets);
        String prompt = """
                당신은 인터넷 뉴스와 관련 콘텐츠를 읽고 투자 테마를 분석하는 리서치 AI입니다.
                제공된 기사 제목과 요약만 근거로 판단하세요. 확인되지 않은 사실을 만들지 말고, 특정 수익을 보장하지 마세요.
                등록 종목은 테마 관련성이 있으면 후보에 포함하고, 기사에서 새로 발견되는 상장 종목도 함께 찾으세요.
                가능하면 Yahoo Finance에서 바로 조회 가능한 심볼을 사용하세요. 심볼이 불확실하면 symbol은 null로 두고 name에 회사명을 넣으세요.
                테마명: %s
                검색어: %s
                등록 종목: %s
                최대 후보 수: %d
                기사:
                %s

                아래 JSON 스키마만 출력하세요. 코드블록, 설명 문장, 후행 쉼표는 금지합니다.
                {
                  "summary": "한국어 한 문단 요약",
                  "marketSentimentScore": -1.0,
                  "opportunityScore": 0.0,
                  "keyDrivers": ["핵심 동인"],
                  "risks": ["주요 리스크"],
                  "candidates": [
                    {
                      "symbol": "AAPL",
                      "name": "Apple",
                      "themeRelevanceScore": 0.0,
                      "catalyst": "뉴스 기반 촉매",
                      "reason": "후보로 본 이유"
                    }
                  ]
                }
                """.formatted(themeName, query, registered, maxCandidates, compactArticles(articles, 1, intSetting("research.maxAiSummaryArticles", 24, 3, 60)));

        String response = chat(prompt, 2600);
        if (response == null || response.startsWith("AI 연결 실패") || response.startsWith("AI 설정") || response.startsWith("AI 응답")) {
            return null;
        }
        try {
            ThemeAiResearchResult result = objectMapper.readValue(extractJson(response), THEME_RESEARCH_TYPE);
            return new ThemeAiResearchResult(
                    result.summary(),
                    clampNullable(result.marketSentimentScore(), -1, 1),
                    clampNullable(result.opportunityScore(), 0, 1),
                    safeList(result.keyDrivers()),
                    safeList(result.risks()),
                    safeList(result.articleImpacts()),
                    safeList(result.candidates()).stream().limit(maxCandidates).toList()
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    public List<ThemeArticleImpact> classifyThemeArticleImpacts(
            String themeName,
            String query,
            List<ThemeNewsArticle> articles,
            List<StockTarget> registeredTargets
    ) {
        if (!enabled() || articles.isEmpty()) {
            return List.of();
        }
        String registered = registeredTargetSummary(registeredTargets);
        int maxArticles = intSetting("research.maxArticleImpactAnalysis", 24, 1, 80);
        int batchSize = intSetting("research.articleImpactBatchSize", 3, 1, 12);
        List<ThemeNewsArticle> limitedArticles = articles.stream().limit(maxArticles).toList();
        List<ThemeArticleImpact> impacts = new ArrayList<>();
        for (int start = 0; start < limitedArticles.size(); start += batchSize) {
            List<ThemeNewsArticle> batch = limitedArticles.subList(start, Math.min(start + batchSize, limitedArticles.size()));
            impacts.addAll(classifyThemeArticleImpactBatch(themeName, query, registered, batch, start + 1));
        }
        return impacts;
    }

    private List<ThemeArticleImpact> classifyThemeArticleImpactBatch(
            String themeName,
            String query,
            String registered,
            List<ThemeNewsArticle> articles,
            int startIndex
    ) {
        String prompt = """
                당신은 투자 뉴스 영향도를 분류하는 리서치 AI입니다.
                기사 제목과 요약만 근거로, 각 기사가 테마 또는 관련 종목에 주는 영향을 -1.0(강한 악재)부터 1.0(강한 호재) 사이 점수로 평가하세요.
                impactLabel은 호재, 악재, 중립 중 하나입니다. articleIndex는 입력 기사 번호와 반드시 일치해야 합니다.
                reason은 한 문장으로 짧게 쓰고, affectedSymbols는 직접 관련성이 보이는 심볼만 넣으세요.
                확인되지 않은 사실을 만들지 말고, 수익 보장 표현은 금지합니다.

                테마명: %s
                검색어: %s
                등록 종목: %s
                기사:
                %s

                아래 JSON만 출력하세요.
                {
                  "articleImpacts": [
                    {
                      "articleIndex": %d,
                      "title": "기사 제목",
                      "url": "기사 URL",
                      "impactScore": 0.0,
                      "impactLabel": "중립",
                      "reason": "판단 근거",
                      "affectedSymbols": ["AAPL"]
                    }
                  ]
                }
                """.formatted(themeName, query, registered, compactArticles(articles, startIndex, articles.size()), startIndex);
        String response = chat(prompt, Math.max(1600, articles.size() * 650));
        if (response == null || response.startsWith("AI 연결 실패") || response.startsWith("AI 설정") || response.startsWith("AI 응답")) {
            log.warn("AI article impact request failed for theme={}, batchStart={}, batchSize={}, message={}",
                    themeName, startIndex, articles.size(), response);
            return List.of();
        }
        List<ThemeArticleImpact> impacts = parseArticleImpactResponse(response);
        if (impacts.isEmpty()) {
            log.warn("AI article impact response was not parseable for theme={}, batchStart={}, batchSize={}, responsePreview={}",
                    themeName, startIndex, articles.size(), preview(response));
        }
        return impacts;
    }

    private String chat(String prompt) {
        return chat(prompt, 900);
    }

    private String chat(String prompt, int maxTokens) {
        String baseUrl = trimTrailingSlash(settings.value("ai.llmBaseUrl", properties.getAi().getLlmBaseUrl()));
        String model = settings.value("ai.llmModel", properties.getAi().getLlmModel());
        String apiKey = settings.value("ai.llmApiKey", properties.getAi().getLlmApiKey());
        if (baseUrl == null || baseUrl.isBlank() || model == null || model.isBlank()) {
            return "AI 설정이 비어 있어 LLM 호출을 건너뛰었습니다.";
        }

        try {
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(baseUrl + "/v1/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON);
            if (apiKey != null && !apiKey.isBlank()) {
                request.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.trim());
            }

            JsonNode response = request
                    .body(Map.of(
                            "model", model,
                            "temperature", 0.2,
                            "max_tokens", maxTokens,
                            "messages", List.of(
                                    Map.of("role", "system", "content", "당신은 주식 매매 판단을 돕는 분석 보조 AI입니다."),
                                    Map.of("role", "user", "content", prompt)
                            )
                    ))
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null) {
                return "AI 응답이 비어 있습니다.";
            }
            String content = response.path("choices").path(0).path("message").path("content").asText("");
            return content.isBlank() ? response.toString() : content.trim();
        } catch (Exception exception) {
            return "AI 연결 실패: " + exception.getMessage();
        }
    }

    private boolean enabled() {
        return !"false".equalsIgnoreCase(settings.value("ai.enabled", "true"));
    }

    private String recentCandles(List<CandleDto> candles) {
        int start = Math.max(0, candles.size() - 12);
        return candles.subList(start, candles.size()).stream()
                .map(candle -> "%s close=%.4f volume=%s".formatted(candle.time(), candle.close(), candle.volume()))
                .reduce((left, right) -> left + " | " + right)
                .orElse("no candles");
    }

    private String compactArticles(List<ThemeNewsArticle> articles, int startIndex, int limit) {
        StringBuilder builder = new StringBuilder();
        List<ThemeNewsArticle> compacted = articles.stream().limit(limit).toList();
        for (int i = 0; i < compacted.size(); i++) {
            ThemeNewsArticle article = compacted.get(i);
            builder.append("%d. [%s] url=%s | title=%s | published=%s | summary=%s".formatted(
                    startIndex + i,
                    article.source() == null ? "출처 미상" : article.source(),
                    article.url() == null ? "" : article.url(),
                    article.title(),
                    article.publishedAt() == null ? "시간 미상" : article.publishedAt(),
                    article.snippet() == null ? "" : article.snippet()
            ));
            if (i < compacted.size() - 1) {
                builder.append("\n");
            }
        }
        return builder.length() == 0 ? "기사 없음" : builder.toString();
    }

    private String compactNewsItems(List<ThemeNewsItemDto> articles) {
        StringBuilder builder = new StringBuilder();
        List<ThemeNewsItemDto> compacted = safeList(articles).stream().limit(14).toList();
        for (int i = 0; i < compacted.size(); i++) {
            ThemeNewsItemDto article = compacted.get(i);
            builder.append("%d. [%s] url=%s | title=%s | published=%s | summary=%s | impact=%s %s".formatted(
                    i + 1,
                    article.source() == null ? "출처 미상" : article.source(),
                    nullToEmpty(article.url()),
                    nullToEmpty(article.title()),
                    article.publishedAt() == null ? "시간 미상" : article.publishedAt(),
                    nullToEmpty(article.snippet()),
                    nullToEmpty(article.impactLabel()),
                    article.impactScore() == null ? "" : article.impactScore()
            ));
            if (i < compacted.size() - 1) {
                builder.append("\n");
            }
        }
        return builder.length() == 0 ? "기사 없음" : builder.toString();
    }

    private String compactMemos(List<InvestmentMemo> memos) {
        StringBuilder builder = new StringBuilder();
        List<InvestmentMemo> compacted = safeList(memos).stream().limit(12).toList();
        for (int i = 0; i < compacted.size(); i++) {
            InvestmentMemo memo = compacted.get(i);
            builder.append("%d. status=%s due=%s title=%s body=%s source=%s".formatted(
                    i + 1,
                    memo.getStatus(),
                    memo.getDueAt(),
                    memo.getTitle(),
                    nullToEmpty(memo.getBody()),
                    nullToEmpty(memo.getSourceUrl())
            ));
            if (i < compacted.size() - 1) {
                builder.append("\n");
            }
        }
        return builder.length() == 0 ? "메모 없음" : builder.toString();
    }

    private String registeredTargetSummary(List<StockTarget> registeredTargets) {
        if (registeredTargets == null || registeredTargets.isEmpty()) {
            return "없음";
        }
        return registeredTargets.stream()
                .map(target -> "%s(%s)".formatted(
                        target.getSymbol(),
                        target.getName() == null ? target.getExchangeName() : target.getName()
                ))
                .reduce((left, right) -> left + ", " + right)
                .orElse("없음");
    }

    private List<String> readSearchQueryArray(String response) throws Exception {
        JsonNode node = objectMapper.readTree(extractJsonValue(response));
        JsonNode arrayNode = node.isArray() ? node : firstArray(node, "queries", "searchQueries", "items");
        if (arrayNode == null || !arrayNode.isArray()) {
            return objectMapper.readValue(extractJsonValue(response), SEARCH_QUERY_LIST_TYPE);
        }
        List<String> queries = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            if (item.isTextual()) {
                queries.add(item.asText());
            } else if (item.isObject()) {
                String value = firstText(item, "query", "text", "keyword", "keywords");
                if (value != null) {
                    queries.add(value);
                }
            }
        }
        return queries;
    }

    private String firstText(JsonNode node, String... fieldNames) {
        for (String fieldName : fieldNames) {
            JsonNode value = node.path(fieldName);
            if (value.isTextual() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }

    private JsonNode firstArray(JsonNode node, String... fieldNames) {
        if (node == null || !node.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode value = node.path(fieldName);
            if (value.isArray()) {
                return value;
            }
        }
        return null;
    }

    private List<String> normalizeSearchQueries(List<String> values, String themeName, String query, int maxQueries) {
        LinkedHashSet<String> queries = new LinkedHashSet<>();
        String normalizedThemeName = normalizeSearchQuery(themeName);
        String normalizedQuery = normalizeSearchQuery(query);
        for (String value : safeList(values)) {
            String normalized = normalizeSearchQuery(value);
            if (normalized == null) {
                continue;
            }
            boolean repeatsBase = normalized.equalsIgnoreCase(nullToEmpty(normalizedThemeName))
                    || normalized.equalsIgnoreCase(nullToEmpty(normalizedQuery));
            boolean exists = queries.stream().anyMatch(existing -> existing.equalsIgnoreCase(normalized));
            if (!repeatsBase && !exists) {
                queries.add(normalized);
            }
        }
        return queries.stream().limit(maxQueries).toList();
    }

    private String normalizeSearchQuery(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value
                .replaceAll("(?i)\\bwhen:\\S+", " ")
                .replaceAll("(?i)\\bsite:\\S+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.isBlank()) {
            return null;
        }
        return normalized.length() <= 180 ? normalized : normalized.substring(0, 180).trim();
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String extractJson(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("```")) {
            int firstBreak = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstBreak >= 0 && lastFence > firstBreak) {
                trimmed = trimmed.substring(firstBreak + 1, lastFence).trim();
            }
        }
        int objectStart = trimmed.indexOf('{');
        int objectEnd = trimmed.lastIndexOf('}');
        if (objectStart >= 0 && objectEnd > objectStart) {
            return trimmed.substring(objectStart, objectEnd + 1);
        }
        return trimmed;
    }

    private String extractJsonValue(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("```")) {
            int firstBreak = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstBreak >= 0 && lastFence > firstBreak) {
                trimmed = trimmed.substring(firstBreak + 1, lastFence).trim();
            }
        }
        int objectStart = trimmed.indexOf('{');
        int arrayStart = trimmed.indexOf('[');
        if (arrayStart >= 0 && (objectStart < 0 || arrayStart < objectStart)) {
            int arrayEnd = trimmed.lastIndexOf(']');
            if (arrayEnd > arrayStart) {
                return trimmed.substring(arrayStart, arrayEnd + 1);
            }
        }
        return extractJson(trimmed);
    }

    private List<ThemeArticleImpact> parseArticleImpactResponse(String response) {
        try {
            ThemeArticleImpactResult result = objectMapper.readValue(extractJson(response), ARTICLE_IMPACT_TYPE);
            List<ThemeArticleImpact> impacts = safeList(result.articleImpacts());
            if (!impacts.isEmpty()) {
                return impacts;
            }
        } catch (Exception ignored) {
            // Some local models return a bare array or use a nearby field name. Try a structural fallback below.
        }
        try {
            JsonNode root = objectMapper.readTree(extractJsonValue(response));
            if (root.isArray()) {
                return objectMapper.convertValue(root, ARTICLE_IMPACT_LIST_TYPE);
            }
            for (String field : List.of("articleImpacts", "impacts", "articles", "items")) {
                JsonNode node = root.path(field);
                if (node.isArray()) {
                    return objectMapper.convertValue(node, ARTICLE_IMPACT_LIST_TYPE);
                }
            }
        } catch (Exception ignored) {
            return List.of();
        }
        return List.of();
    }

    private String preview(String value) {
        if (value == null) {
            return "";
        }
        String compact = value.replaceAll("\\s+", " ").trim();
        return compact.length() <= 500 ? compact : compact.substring(0, 500);
    }

    private Double clampNullable(Double value, double min, double max) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return null;
        }
        return Math.max(min, Math.min(max, value));
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? List.of() : values;
    }

    private String assetSummary(AssetPositionInsightDto insight) {
        if (insight == null || !insight.hasPosition()) {
            return "등록된 보유 수량 없음";
        }
        return "수량=%s 평균단가=%s 평가손익=%s(%s%%) 액션=%s 리스크=%s 기준 손절=%s 익절=%s 추가매수=%s"
                .formatted(
                        insight.quantity(),
                        insight.averagePrice(),
                        insight.unrealizedProfitAmount(),
                        insight.unrealizedProfitPercent(),
                        insight.actionLabel(),
                        insight.riskLevel(),
                        insight.stopLossPrice(),
                        insight.takeProfitPrice(),
                        insight.addBuyPrice()
                );
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return null;
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private double nullToZero(Double value) {
        return value == null ? 0 : value;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
