package com.stockwatcher.service;

import com.stockwatcher.domain.AppUser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.IndicatorDefinition;
import com.stockwatcher.domain.StockIndicatorSetting;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.ThemeResearchRun;
import com.stockwatcher.domain.ThemeWatch;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.ThemeNewsItemDto;
import com.stockwatcher.dto.ThemeResearchRunResponse;
import com.stockwatcher.dto.ThemeStockRecommendationDto;
import com.stockwatcher.dto.ThemeWatchRequest;
import com.stockwatcher.dto.ThemeWatchResponse;
import com.stockwatcher.repository.IndicatorDefinitionRepository;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.repository.ThemeResearchRunRepository;
import com.stockwatcher.repository.ThemeWatchRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ThemeResearchService {
    private static final Pattern SYMBOL_PATTERN = Pattern.compile("\\b[A-Z][A-Z0-9._=^\\-]{1,11}\\b");
    private static final TypeReference<List<ThemeNewsItemDto>> ARTICLE_LIST_TYPE = new TypeReference<>() {
    };

    private final ThemeWatchRepository themeWatchRepository;
    private final ThemeResearchRunRepository themeResearchRunRepository;
    private final StockTargetRepository stockTargetRepository;
    private final IndicatorDefinitionRepository indicatorDefinitionRepository;
    private final ThemeNewsCollectorService newsCollectorService;
    private final AiClientService aiClientService;
    private final MarketDataService marketDataService;
    private final IndicatorCalculatorService calculatorService;
    private final SystemSettingService settings;
    private final CurrentUserService currentUserService;
    private final DtoMapper mapper;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    public ThemeResearchService(
            ThemeWatchRepository themeWatchRepository,
            ThemeResearchRunRepository themeResearchRunRepository,
            StockTargetRepository stockTargetRepository,
            IndicatorDefinitionRepository indicatorDefinitionRepository,
            ThemeNewsCollectorService newsCollectorService,
            AiClientService aiClientService,
            MarketDataService marketDataService,
            IndicatorCalculatorService calculatorService,
            SystemSettingService settings,
            CurrentUserService currentUserService,
            DtoMapper mapper,
            ObjectMapper objectMapper,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.themeWatchRepository = themeWatchRepository;
        this.themeResearchRunRepository = themeResearchRunRepository;
        this.stockTargetRepository = stockTargetRepository;
        this.indicatorDefinitionRepository = indicatorDefinitionRepository;
        this.newsCollectorService = newsCollectorService;
        this.aiClientService = aiClientService;
        this.marketDataService = marketDataService;
        this.calculatorService = calculatorService;
        this.settings = settings;
        this.currentUserService = currentUserService;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
    }

    public List<ThemeWatchResponse> list() {
        return themeWatchRepository.findAllByOwnerOrderByNameAsc(currentUserService.requireUser()).stream()
                .map(mapper::themeWatch)
                .toList();
    }

    public ThemeWatch getEntity(Long id) {
        return themeWatchRepository.findByIdAndOwner(id, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("테마를 찾을 수 없습니다."));
    }

    public ThemeWatchResponse get(Long id) {
        return mapper.themeWatch(getEntity(id));
    }

    @Transactional
    public ThemeWatchResponse create(ThemeWatchRequest request) {
        AppUser owner = currentUserService.requireUser();
        String name = normalizeName(request.name());
        themeWatchRepository.findByOwnerAndName(owner, name).ifPresent(existing -> {
            throw new IllegalArgumentException("이미 등록된 테마입니다: " + name);
        });
        ThemeWatch theme = new ThemeWatch();
        theme.setOwner(owner);
        apply(theme, request);
        return mapper.themeWatch(themeWatchRepository.save(theme));
    }

    @Transactional
    public ThemeWatchResponse update(Long id, ThemeWatchRequest request) {
        AppUser owner = currentUserService.requireUser();
        ThemeWatch theme = getEntity(id);
        String name = normalizeName(request.name());
        themeWatchRepository.findByOwnerAndName(owner, name).ifPresent(existing -> {
            if (!existing.getId().equals(theme.getId())) {
                throw new IllegalArgumentException("이미 등록된 테마입니다: " + name);
            }
        });
        apply(theme, request);
        return mapper.themeWatch(themeWatchRepository.save(theme));
    }

    @Transactional
    public void delete(Long id) {
        ThemeWatch theme = getEntity(id);
        themeResearchRunRepository.deleteByThemeWatch(theme);
        themeWatchRepository.delete(theme);
    }

    @Transactional
    public ThemeResearchRunResponse analyze(Long themeId, boolean includeAi) {
        ThemeWatch theme = getEntity(themeId);
        List<StockTarget> targets = stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser());
        List<String> expandedQueries = includeAi
                ? aiClientService.expandThemeSearchQueries(theme.getName(), theme.getQuery(), targets)
                : List.of();
        List<ThemeNewsArticle> articles = newsCollectorService.collect(theme, targets, expandedQueries);
        int maxRecommendations = Math.max(1, Math.min(30, theme.getMaxRecommendations()));
        ThemeAiResearchResult aiResult = includeAi
                ? aiClientService.analyzeThemeResearch(theme.getName(), theme.getQuery(), articles, targets, maxRecommendations)
                : null;
        List<ThemeArticleImpact> articleImpacts = includeAi
                ? aiClientService.classifyThemeArticleImpacts(theme.getName(), theme.getQuery(), articles, targets)
                : List.of();
        if (articleImpacts.isEmpty() && aiResult != null) {
            articleImpacts = safeList(aiResult.articleImpacts());
        }
        List<ThemeStockRecommendationDto> recommendations = buildRecommendations(
                theme,
                articles,
                targets,
                aiResult,
                maxRecommendations
        );

        String summary = firstNonBlank(
                aiResult == null ? null : aiResult.summary(),
                fallbackSummary(theme, articles, recommendations)
        );
        Double sentimentScore = firstNonNull(
                aiResult == null ? null : aiResult.marketSentimentScore(),
                fallbackSentiment(recommendations)
        );
        Double opportunityScore = firstNonNull(
                aiResult == null ? null : aiResult.opportunityScore(),
                fallbackOpportunity(recommendations)
        );
        List<String> keyDrivers = aiResult == null ? fallbackDrivers(articles) : safeList(aiResult.keyDrivers());
        List<String> risks = aiResult == null ? fallbackRisks() : safeList(aiResult.risks());
        Map<Integer, ThemeArticleImpact> impactsByIndex = impactsByIndex(articleImpacts);
        Map<String, ThemeArticleImpact> impactsByArticle = impactsByArticle(articleImpacts);
        Map<String, Integer> clusterSizes = articleClusterSizes(articles);
        Set<String> seenClusters = new HashSet<>();
        List<ThemeNewsItemDto> articleDtos = new ArrayList<>();
        for (int i = 0; i < articles.size(); i++) {
            ThemeNewsArticle article = articles.get(i);
            ThemeArticleImpact impact = impactsByIndex.getOrDefault(i + 1, impactsByArticle.get(articleKey(article.title(), article.url())));
            String clusterKey = articleClusterKey(article.title(), article.snippet());
            boolean duplicate = !seenClusters.add(clusterKey);
            articleDtos.add(articleDto(theme, article, impact, clusterKey, clusterSizes.getOrDefault(clusterKey, 1), duplicate));
        }

        ThemeResearchRun run = new ThemeResearchRun();
        run.setThemeWatch(theme);
        run.setThemeName(theme.getName());
        run.setQuery(theme.getQuery());
        run.setSummary(summary);
        run.setSentimentScore(sentimentScore);
        run.setOpportunityScore(opportunityScore);
        run.setKeyDriversJson(writeJson(keyDrivers));
        run.setRisksJson(writeJson(risks));
        run.setArticlesJson(writeJson(articleDtos));
        run.setRecommendationsJson(writeJson(recommendations));
        ThemeResearchRun saved = themeResearchRunRepository.save(run);

        theme.setLastSummary(summary);
        theme.setLastSentimentScore(sentimentScore);
        theme.setLastOpportunityScore(opportunityScore);
        theme.setLastRecommendationCount(recommendations.size());
        theme.setLastCollectedAt(Instant.now());
        themeWatchRepository.save(theme);

        ThemeResearchRunResponse response = themeRunResponse(saved, targets);
        if (theme.getOwner() != null) {
            messagingTemplate.convertAndSend("/topic/users/" + theme.getOwner().getId() + "/themes", response);
            messagingTemplate.convertAndSend("/topic/users/" + theme.getOwner().getId() + "/themes/" + theme.getId(), response);
        }
        return response;
    }

    @Transactional
    public List<ThemeResearchRunResponse> history(Long themeId) {
        ThemeWatch theme = getEntity(themeId);
        List<StockTarget> targets = stockTargetRepository.findAllByOwnerOrderBySymbolAsc(currentUserService.requireUser());
        return themeResearchRunRepository.findTop20ByThemeWatchOrderByCreatedAtDesc(theme).stream()
                .map(run -> themeRunResponse(run, targets))
                .toList();
    }

    public List<ThemeNewsItemDto> stockArticles(Long targetId) {
        StockTarget target = stockTargetRepository.findByIdAndOwner(targetId, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("종목을 찾을 수 없습니다."));
        List<ThemeNewsItemDto> articles = new ArrayList<>();
        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            for (ThemeNewsItemDto article : readArticles(run.getArticlesJson())) {
                ThemeNewsItemDto withTheme = ensureThemeName(article, run.getThemeName());
                if (matchesStockArticle(withTheme, target)
                        && articles.stream().noneMatch(existing -> sameArticle(existing, withTheme))) {
                    articles.add(withTheme);
                }
            }
        }
        return articles.stream()
                .sorted(Comparator.comparing(
                        ThemeNewsItemDto::publishedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .limit(30)
                .toList();
    }

    private List<ThemeStockRecommendationDto> buildRecommendations(
            ThemeWatch theme,
            List<ThemeNewsArticle> articles,
            List<StockTarget> targets,
            ThemeAiResearchResult aiResult,
            int maxRecommendations
    ) {
        Map<String, CandidateSeed> candidates = new LinkedHashMap<>();
        Map<String, StockTarget> registeredBySymbol = registeredMap(targets);

        for (StockTarget target : targets) {
            addCandidate(candidates, registeredSeed(target, articles));
        }

        if (aiResult != null) {
            for (ThemeAiCandidate candidate : safeList(aiResult.candidates())) {
                addCandidate(candidates, new CandidateSeed(
                        candidate.symbol(),
                        candidate.name(),
                        false,
                        clamp(nullToDefault(candidate.themeRelevanceScore(), 0.65), 0, 1),
                        candidate.catalyst(),
                        candidate.reason()
                ));
            }
        }

        extractSymbolCandidates(articles).stream()
                .map(symbol -> new CandidateSeed(symbol, null, false, 0.5, "뉴스 본문에서 반복 포착", "뉴스 제목과 요약에서 식별된 심볼 후보입니다."))
                .forEach(seed -> addCandidate(candidates, seed));

        int maxCandidates = intSetting("research.maxCandidateSymbols", 40, maxRecommendations, 200);
        List<StockIndicatorSetting> defaultSettings = defaultIndicatorSettings();
        List<ThemeStockRecommendationDto> scored = new ArrayList<>();

        candidates.values().stream()
                .sorted(Comparator
                        .comparing(CandidateSeed::registered).reversed()
                        .thenComparing(CandidateSeed::themeRelevanceScore, Comparator.reverseOrder()))
                .limit(maxCandidates)
                .forEach(seed -> resolveCandidate(seed).ifPresent(resolved -> {
                    if (scored.stream().anyMatch(item -> item.symbol().equalsIgnoreCase(resolved.symbol()))) {
                        return;
                    }
                    analyzeCandidate(theme, resolved, seed, registeredBySymbol, defaultSettings).ifPresent(scored::add);
                }));

        List<ThemeStockRecommendationDto> sorted = scored.stream()
                .sorted(Comparator
                        .comparing((ThemeStockRecommendationDto item) -> nullToDefault(item.recommendationLevel(), 0), Comparator.reverseOrder())
                        .thenComparing(item -> nullToDefault(item.signalScore(), 0.0), Comparator.reverseOrder())
                        .thenComparing(item -> nullToDefault(item.themeRelevanceScore(), 0.0), Comparator.reverseOrder()))
                .toList();
        return keepUnregisteredIfAvailable(sorted, maxRecommendations);
    }

    private Optional<ThemeStockRecommendationDto> analyzeCandidate(
            ThemeWatch theme,
            ResolvedCandidate resolved,
            CandidateSeed seed,
            Map<String, StockTarget> registeredBySymbol,
            List<StockIndicatorSetting> defaultSettings
    ) {
        try {
            MarketSeries series = marketDataService.fetchSeries(resolved.symbol(), "6mo", "1d");
            RecommendationResult result = calculatorService.analyze(series, defaultSettings);
            BigDecimal price = resolvePrice(series);
            StockTarget registeredTarget = registeredBySymbol.get(series.symbol().toUpperCase(Locale.ROOT));
            boolean registered = registeredTarget != null || seed.registered();
            String name = resolveCandidateName(resolved.symbol(), registeredTarget, resolved.name(), seed.name());
            return Optional.of(new ThemeStockRecommendationDto(
                    series.symbol(),
                    name,
                    registered,
                    price,
                    changePercent(series.candles()),
                    result.level(),
                    result.action().name(),
                    result.signalScore(),
                    result.confidence(),
                    seed.themeRelevanceScore(),
                    firstNonBlank(seed.catalyst(), theme.getName() + " 관련 뉴스 흐름"),
                    firstNonBlank(seed.reason(), result.summary()),
                    topSignals(result)
            ));
        } catch (Exception firstFailure) {
            if (seed.name() == null || seed.name().isBlank()) {
                return Optional.empty();
            }
            Optional<MarketSearchResult> searchResult = marketDataService.searchBestQuote(seed.name());
            if (searchResult.isEmpty() || searchResult.get().symbol().equalsIgnoreCase(resolved.symbol())) {
                return Optional.empty();
            }
            return analyzeCandidate(theme, new ResolvedCandidate(searchResult.get().symbol(), searchResult.get().name()), seed, registeredBySymbol, defaultSettings);
        }
    }

    private Optional<ResolvedCandidate> resolveCandidate(CandidateSeed seed) {
        String symbol = normalizeSymbol(seed.symbol());
        if (symbol != null) {
            try {
                if (symbol.matches("\\d{6}")) {
                    symbol = marketDataService.resolveTradableSymbol(symbol);
                }
                return Optional.of(new ResolvedCandidate(symbol, seed.name()));
            } catch (Exception ignored) {
                if (seed.name() == null || seed.name().isBlank()) {
                    return Optional.empty();
                }
            }
        }
        if (seed.name() == null || seed.name().isBlank()) {
            return Optional.empty();
        }
        return marketDataService.searchBestQuote(seed.name())
                .map(result -> new ResolvedCandidate(result.symbol(), firstNonBlank(seed.name(), result.name())));
    }

    private ThemeResearchRunResponse themeRunResponse(ThemeResearchRun run, List<StockTarget> targets) {
        ThemeResearchRunResponse response = mapper.themeRun(run);
        List<ThemeStockRecommendationDto> recommendations = enrichRecommendationNames(response.recommendations(), targets);
        return new ThemeResearchRunResponse(
                response.id(),
                response.themeId(),
                response.themeName(),
                response.query(),
                response.summary(),
                response.sentimentScore(),
                response.opportunityScore(),
                response.keyDrivers(),
                response.risks(),
                response.articles(),
                recommendations,
                response.createdAt()
        );
    }

    private List<ThemeStockRecommendationDto> enrichRecommendationNames(
            List<ThemeStockRecommendationDto> recommendations,
            List<StockTarget> targets
    ) {
        Map<String, StockTarget> registeredBySymbol = registeredMap(targets);
        Map<String, String> resolvedNames = new LinkedHashMap<>();
        return safeList(recommendations).stream()
                .map(item -> {
                    String key = normalizeSymbol(item.symbol());
                    StockTarget registeredTarget = key == null ? null : registeredBySymbol.get(key);
                    String searchedName = key == null ? null : resolvedNames.get(key);
                    if (key != null && !resolvedNames.containsKey(key)) {
                        searchedName = marketDataService.searchExactQuoteName(item.symbol()).orElse("");
                        resolvedNames.put(key, searchedName);
                    }
                    String name = firstNonBlank(
                            registeredTarget == null ? null : registeredTarget.getName(),
                            firstNonBlank(item.name(), searchedName)
                    );
                    if (name == null || name.isBlank() || name.equals(item.name())) {
                        return item;
                    }
                    return new ThemeStockRecommendationDto(
                            item.symbol(),
                            name,
                            item.registered(),
                            item.price(),
                            item.changePercent(),
                            item.recommendationLevel(),
                            item.recommendationAction(),
                            item.signalScore(),
                            item.confidence(),
                            item.themeRelevanceScore(),
                            item.catalyst(),
                            item.reason(),
                            item.topSignals()
                    );
                })
                .toList();
    }

    private String resolveCandidateName(String symbol, StockTarget registeredTarget, String preferredName, String fallbackName) {
        String name = firstNonBlank(
                registeredTarget == null ? null : registeredTarget.getName(),
                firstNonBlank(preferredName, fallbackName)
        );
        if (name != null && !name.isBlank()) {
            return name;
        }
        return marketDataService.searchExactQuoteName(symbol).orElse(null);
    }

    private CandidateSeed registeredSeed(StockTarget target, List<ThemeNewsArticle> articles) {
        long matchedArticles = articles.stream().filter(article -> mentions(article, target)).count();
        double relevance = matchedArticles == 0 ? 0.45 : clamp(0.5 + (matchedArticles * 0.08), 0, 1);
        String reason = matchedArticles == 0
                ? "등록 종목이므로 테마 리서치 검증 대상에 포함했습니다."
                : "테마 뉴스에서 %d건 포착된 등록 종목입니다.".formatted(matchedArticles);
        return new CandidateSeed(
                target.getSymbol(),
                target.getName(),
                true,
                relevance,
                target.getName() == null ? target.getSymbol() : target.getName(),
                reason
        );
    }

    private boolean mentions(ThemeNewsArticle article, StockTarget target) {
        String text = article.searchableText().toUpperCase(Locale.ROOT);
        if (text.contains(target.getSymbol().toUpperCase(Locale.ROOT))) {
            return true;
        }
        return target.getName() != null && text.contains(target.getName().toUpperCase(Locale.ROOT));
    }

    private List<String> extractSymbolCandidates(List<ThemeNewsArticle> articles) {
        List<String> symbols = new ArrayList<>();
        for (ThemeNewsArticle article : articles) {
            Matcher matcher = SYMBOL_PATTERN.matcher(article.searchableText());
            while (matcher.find() && symbols.size() < intSetting("research.maxCandidateSymbols", 40, 1, 200)) {
                String symbol = normalizeSymbol(matcher.group());
                if (symbol != null && symbols.stream().noneMatch(existing -> existing.equalsIgnoreCase(symbol))) {
                    symbols.add(symbol);
                }
            }
        }
        return symbols;
    }

    private List<ThemeStockRecommendationDto> keepUnregisteredIfAvailable(
            List<ThemeStockRecommendationDto> sorted,
            int maxRecommendations
    ) {
        List<ThemeStockRecommendationDto> top = new ArrayList<>(sorted.stream().limit(maxRecommendations).toList());
        boolean hasUnregistered = top.stream().anyMatch(item -> !item.registered());
        if (hasUnregistered || top.size() < maxRecommendations) {
            return top;
        }
        sorted.stream()
                .filter(item -> !item.registered())
                .findFirst()
                .ifPresent(item -> top.set(top.size() - 1, item));
        return top;
    }

    private List<StockIndicatorSetting> defaultIndicatorSettings() {
        List<IndicatorDefinition> definitions = indicatorDefinitionRepository.findByEnabledTrueOrderByCategoryAscNameAsc();
        return definitions.stream().map(definition -> {
            StockIndicatorSetting setting = new StockIndicatorSetting();
            setting.setIndicatorDefinition(definition);
            setting.setEnabled(true);
            setting.setWeight(1.0);
            setting.setParamsJson("{}");
            return setting;
        }).toList();
    }

    private Map<String, StockTarget> registeredMap(List<StockTarget> targets) {
        Map<String, StockTarget> registered = new LinkedHashMap<>();
        for (StockTarget target : targets) {
            registered.put(target.getSymbol().toUpperCase(Locale.ROOT), target);
        }
        return registered;
    }

    private void addCandidate(Map<String, CandidateSeed> candidates, CandidateSeed seed) {
        String key = seed.symbol() == null || seed.symbol().isBlank()
                ? "name:" + nullToEmpty(seed.name()).toLowerCase(Locale.ROOT)
                : "symbol:" + seed.symbol().trim().toUpperCase(Locale.ROOT);
        if (key.endsWith(":")) {
            return;
        }
        CandidateSeed current = candidates.get(key);
        if (current == null || seed.themeRelevanceScore() > current.themeRelevanceScore() || (seed.registered() && !current.registered())) {
            candidates.put(key, seed);
        }
    }

    private Map<Integer, ThemeArticleImpact> impactsByIndex(List<ThemeArticleImpact> articleImpacts) {
        Map<Integer, ThemeArticleImpact> impacts = new LinkedHashMap<>();
        for (ThemeArticleImpact impact : safeList(articleImpacts)) {
            if (impact.articleIndex() != null && impact.articleIndex() > 0) {
                impacts.put(impact.articleIndex(), impact);
            }
        }
        return impacts;
    }

    private Map<String, ThemeArticleImpact> impactsByArticle(List<ThemeArticleImpact> articleImpacts) {
        Map<String, ThemeArticleImpact> impacts = new LinkedHashMap<>();
        for (ThemeArticleImpact impact : safeList(articleImpacts)) {
            String key = articleKey(impact.title(), impact.url());
            if (!key.isBlank()) {
                impacts.put(key, impact);
            }
        }
        return impacts;
    }

    private ThemeNewsItemDto articleDto(
            ThemeWatch theme,
            ThemeNewsArticle article,
            ThemeArticleImpact impact,
            String clusterKey,
            int clusterSize,
            boolean duplicate
    ) {
        Double impactScore = clampNullable(impact == null ? null : impact.impactScore(), -1, 1);
        String impactLabel = impact == null ? null : normalizeImpactLabel(impact.impactLabel(), impactScore);
        List<String> affectedSymbols = mergeSymbols(
                impact == null ? List.of() : safeList(impact.affectedSymbols()),
                article.matchedSymbol()
        );
        double trustScore = sourceTrustScore(article, duplicate);
        return new ThemeNewsItemDto(
                article.title(),
                article.source(),
                article.url(),
                article.publishedAt(),
                article.snippet(),
                article.matchedSymbol(),
                theme.getName(),
                impactLabel,
                impactScore,
                impact == null ? null : impact.reason(),
                affectedSymbols,
                trustScore,
                sourceTrustLabel(trustScore),
                clusterKey,
                clusterSize,
                duplicate
        );
    }

    private List<ThemeNewsItemDto> readArticles(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ARTICLE_LIST_TYPE);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private ThemeNewsItemDto ensureThemeName(ThemeNewsItemDto article, String themeName) {
        if (article.themeName() != null && !article.themeName().isBlank()) {
            return article;
        }
        return new ThemeNewsItemDto(
                article.title(),
                article.source(),
                article.url(),
                article.publishedAt(),
                article.snippet(),
                article.matchedSymbol(),
                themeName,
                article.impactLabel(),
                article.impactScore(),
                article.impactReason(),
                safeList(article.affectedSymbols()),
                article.sourceTrustScore(),
                article.sourceTrustLabel(),
                article.clusterKey(),
                article.clusterSize(),
                article.duplicate()
        );
    }

    private boolean matchesStockArticle(ThemeNewsItemDto article, StockTarget target) {
        String symbol = target.getSymbol().toUpperCase(Locale.ROOT);
        if (article.matchedSymbol() != null && article.matchedSymbol().equalsIgnoreCase(symbol)) {
            return true;
        }
        if (safeList(article.affectedSymbols()).stream().anyMatch(value -> value != null && value.equalsIgnoreCase(symbol))) {
            return true;
        }
        String text = "%s %s %s".formatted(
                article.title() == null ? "" : article.title(),
                article.snippet() == null ? "" : article.snippet(),
                article.source() == null ? "" : article.source()
        ).toUpperCase(Locale.ROOT);
        if (text.contains(symbol)) {
            return true;
        }
        return target.getName() != null && text.contains(target.getName().toUpperCase(Locale.ROOT));
    }

    private boolean sameArticle(ThemeNewsItemDto left, ThemeNewsItemDto right) {
        if (left.url() != null && right.url() != null) {
            return left.url().equals(right.url());
        }
        return left.title() != null && left.title().equals(right.title());
    }

    private List<String> mergeSymbols(List<String> symbols, String matchedSymbol) {
        List<String> merged = new ArrayList<>();
        for (String symbol : symbols) {
            String normalized = normalizeSymbol(symbol);
            if (normalized != null && merged.stream().noneMatch(existing -> existing.equalsIgnoreCase(normalized))) {
                merged.add(normalized);
            }
        }
        String normalizedMatched = normalizeSymbol(matchedSymbol);
        if (normalizedMatched != null && merged.stream().noneMatch(existing -> existing.equalsIgnoreCase(normalizedMatched))) {
            merged.add(normalizedMatched);
        }
        return merged;
    }

    private String normalizeImpactLabel(String label, Double score) {
        if (label != null && !label.isBlank()) {
            String normalized = label.trim();
            if (normalized.contains("호재") || normalized.equalsIgnoreCase("positive")) {
                return "호재";
            }
            if (normalized.contains("악재") || normalized.equalsIgnoreCase("negative")) {
                return "악재";
            }
            if (normalized.contains("중립") || normalized.equalsIgnoreCase("neutral")) {
                return "중립";
            }
        }
        if (score == null) {
            return "중립";
        }
        if (score > 0.15) {
            return "호재";
        }
        if (score < -0.15) {
            return "악재";
        }
        return "중립";
    }

    private String articleKey(String title, String url) {
        String value = url == null || url.isBlank() ? title : url;
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private Map<String, Integer> articleClusterSizes(List<ThemeNewsArticle> articles) {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        for (ThemeNewsArticle article : articles) {
            String key = articleClusterKey(article.title(), article.snippet());
            sizes.put(key, sizes.getOrDefault(key, 0) + 1);
        }
        return sizes;
    }

    private String articleClusterKey(String title, String snippet) {
        String base = firstNonBlank(title, snippet);
        if (base == null || base.isBlank()) {
            return "unknown";
        }
        String normalized = base.toLowerCase(Locale.ROOT)
                .replaceAll("https?://\\S+", " ")
                .replaceAll("[^\\p{IsHangul}a-z0-9]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.length() <= 48) {
            return normalized;
        }
        return normalized.substring(0, 48).trim();
    }

    private double sourceTrustScore(ThemeNewsArticle article, boolean duplicate) {
        double score = 0.42;
        if (article.source() != null && !article.source().isBlank()) {
            score += 0.18;
        }
        if (article.url() != null && !article.url().isBlank()) {
            score += 0.08;
        }
        if (article.publishedAt() != null) {
            score += 0.12;
        }
        if (article.snippet() != null && article.snippet().length() >= 40) {
            score += 0.12;
        }
        if (article.title() != null && article.title().length() >= 12) {
            score += 0.08;
        }
        if (duplicate) {
            score -= 0.15;
        }
        return Math.round(clamp(score, 0, 1) * 100.0) / 100.0;
    }

    private String sourceTrustLabel(Double score) {
        if (score == null) {
            return "미확인";
        }
        if (score >= 0.75) {
            return "높음";
        }
        if (score >= 0.55) {
            return "보통";
        }
        return "낮음";
    }

    private List<String> topSignals(RecommendationResult result) {
        return result.indicators().stream()
                .sorted(Comparator.comparing((IndicatorSignal signal) -> Math.abs(signal.score())).reversed())
                .limit(3)
                .map(signal -> "%s %s(%.2f)".formatted(signal.name(), signal.recommendation(), signal.score()))
                .toList();
    }

    private BigDecimal resolvePrice(MarketSeries series) {
        if (series.regularMarketPrice() != null) {
            return series.regularMarketPrice();
        }
        return BigDecimal.valueOf(series.candles().get(series.candles().size() - 1).close());
    }

    private Double changePercent(List<CandleDto> candles) {
        if (candles.size() < 2) {
            return null;
        }
        double latest = candles.get(candles.size() - 1).close();
        double previous = candles.get(candles.size() - 2).close();
        if (previous == 0) {
            return null;
        }
        return Math.round(((latest - previous) / previous) * 10000_00.0) / 10000.0;
    }

    private String fallbackSummary(ThemeWatch theme, List<ThemeNewsArticle> articles, List<ThemeStockRecommendationDto> recommendations) {
        long buyCount = recommendations.stream().filter(item -> nullToDefault(item.recommendationLevel(), 0) >= 4).count();
        return "%s 테마에서 최근 콘텐츠 %d건을 수집했고, 검증된 후보 %d개 중 매수 우위 신호는 %d개입니다."
                .formatted(theme.getName(), articles.size(), recommendations.size(), buyCount);
    }

    private Double fallbackSentiment(List<ThemeStockRecommendationDto> recommendations) {
        return recommendations.stream()
                .map(ThemeStockRecommendationDto::signalScore)
                .filter(value -> value != null && !value.isNaN())
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0);
    }

    private Double fallbackOpportunity(List<ThemeStockRecommendationDto> recommendations) {
        return recommendations.stream()
                .mapToDouble(item -> {
                    double level = nullToDefault(item.recommendationLevel(), 3) / 5.0;
                    double relevance = nullToDefault(item.themeRelevanceScore(), 0.0);
                    return (level * 0.7) + (relevance * 0.3);
                })
                .average()
                .orElse(0);
    }

    private List<String> fallbackDrivers(List<ThemeNewsArticle> articles) {
        return articles.stream()
                .map(ThemeNewsArticle::title)
                .filter(title -> title != null && !title.isBlank())
                .limit(5)
                .toList();
    }

    private List<String> fallbackRisks() {
        return List.of("뉴스 제목과 요약 중심 분석이므로 원문, 실적, 공시, 거래량을 함께 확인해야 합니다.");
    }

    private void apply(ThemeWatch theme, ThemeWatchRequest request) {
        theme.setName(normalizeName(request.name()));
        theme.setQuery(firstNonBlank(request.query(), request.name()).trim());
        theme.setEnabled(request.enabled() == null || request.enabled());
        theme.setRefreshIntervalSeconds(request.refreshIntervalSeconds() == null
                ? intSetting("research.defaultRefreshIntervalSeconds", 900, 60, 86400)
                : request.refreshIntervalSeconds());
        theme.setMaxRecommendations(request.maxRecommendations() == null ? 10 : request.maxRecommendations());
    }

    private String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("테마명은 필수입니다.");
        }
        return name.trim();
    }

    private String normalizeSymbol(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            return null;
        }
        String normalized = symbol.trim().replace("$", "").toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9._=^\\-]+")) {
            return null;
        }
        return normalized;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ignored) {
            return "[]";
        }
    }

    private int intSetting(String key, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(settings.value(key, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private Double clampNullable(Double value, double min, double max) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return null;
        }
        return Math.max(min, Math.min(max, value));
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private <T> T firstNonNull(T first, T second) {
        return first == null ? second : first;
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? List.of() : values;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private double nullToDefault(Double value, double fallback) {
        return value == null || value.isNaN() || value.isInfinite() ? fallback : value;
    }

    private int nullToDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private record CandidateSeed(
            String symbol,
            String name,
            boolean registered,
            double themeRelevanceScore,
            String catalyst,
            String reason
    ) {
    }

    private record ResolvedCandidate(String symbol, String name) {
    }
}
