package com.stockwatcher.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockwatcher.domain.InvestmentMemo;
import com.stockwatcher.domain.MarketEvent;
import com.stockwatcher.domain.StockTarget;
import com.stockwatcher.domain.ThemeResearchRun;
import com.stockwatcher.dto.MarketEventRequest;
import com.stockwatcher.dto.MarketEventResponse;
import com.stockwatcher.dto.ThemeNewsItemDto;
import com.stockwatcher.repository.InvestmentMemoRepository;
import com.stockwatcher.repository.MarketEventRepository;
import com.stockwatcher.repository.StockTargetRepository;
import com.stockwatcher.repository.ThemeResearchRunRepository;
import com.stockwatcher.security.CurrentUserService;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class MarketEventService {
    private static final TypeReference<List<ThemeNewsItemDto>> ARTICLE_LIST_TYPE = new TypeReference<>() {
    };

    private final MarketEventRepository marketEventRepository;
    private final StockTargetRepository stockTargetRepository;
    private final ThemeResearchRunRepository themeResearchRunRepository;
    private final InvestmentMemoRepository memoRepository;
    private final MarketDataService marketDataService;
    private final AiClientService aiClientService;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public MarketEventService(
            MarketEventRepository marketEventRepository,
            StockTargetRepository stockTargetRepository,
            ThemeResearchRunRepository themeResearchRunRepository,
            InvestmentMemoRepository memoRepository,
            MarketDataService marketDataService,
            AiClientService aiClientService,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper
    ) {
        this.marketEventRepository = marketEventRepository;
        this.stockTargetRepository = stockTargetRepository;
        this.themeResearchRunRepository = themeResearchRunRepository;
        this.memoRepository = memoRepository;
        this.marketDataService = marketDataService;
        this.aiClientService = aiClientService;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    public List<MarketEventResponse> upcoming() {
        return marketEventRepository.findTop80ByOwner_IdAndEventAtAfterOrderByEventAtAsc(
                currentUserService.requireUserId(),
                Instant.now().minus(12, ChronoUnit.HOURS)
        )
                .stream()
                .map(this::response)
                .toList();
    }

    public List<MarketEventResponse> upcoming(Long targetId) {
        StockTarget target = target(targetId);
        return marketEventRepository.findTop80ByStockTargetAndEventAtAfterOrderByEventAtAsc(target, Instant.now().minus(12, ChronoUnit.HOURS))
                .stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public List<MarketEventResponse> refresh(Long targetId, boolean includeAi) {
        StockTarget target = target(targetId);
        List<MarketEventCandidate> candidates = new ArrayList<>();
        candidates.addAll(safeProviderEvents(target));
        candidates.addAll(memoEvents(target));
        if (includeAi) {
            candidates.addAll(aiClientService.extractMarketEvents(target, stockArticles(target), memoRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target)));
        }
        return candidates.stream()
                .filter(candidate -> candidate.title() != null && !candidate.title().isBlank())
                .filter(candidate -> candidate.eventAt() != null)
                .map(candidate -> upsert(target, candidate))
                .sorted(Comparator.comparing(MarketEvent::getEventAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::response)
                .toList();
    }

    @Transactional
    public MarketEventResponse create(MarketEventRequest request) {
        StockTarget target = request.targetId() == null ? null : target(request.targetId());
        MarketEvent event = new MarketEvent();
        apply(event, target, request);
        event.setOwner(currentUserService.requireUser());
        event.setGeneratedBy("USER");
        return response(marketEventRepository.save(event));
    }

    @Transactional
    public void delete(Long eventId) {
        MarketEvent event = marketEventRepository.findByIdAndOwner(eventId, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("이벤트를 찾을 수 없습니다."));
        marketEventRepository.delete(event);
    }

    public MarketEventResponse response(MarketEvent event) {
        return new MarketEventResponse(
                event.getId(),
                event.getStockTarget() == null ? null : event.getStockTarget().getId(),
                event.getSymbol(),
                event.getTitle(),
                event.getCategory(),
                event.getTone(),
                event.getImpactScore(),
                event.getEventAt(),
                event.getSourceUrl(),
                event.getSource(),
                event.getGeneratedBy(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }

    private MarketEvent upsert(StockTarget target, MarketEventCandidate candidate) {
        MarketEvent event = marketEventRepository
                .findByStockTargetAndTitleAndEventAtAndCategory(target, normalizeTitle(candidate.title()), candidate.eventAt(), normalizeCategory(candidate.category()))
                .orElseGet(MarketEvent::new);
        event.setStockTarget(target);
        event.setOwner(target.getOwner());
        event.setSymbol(target.getSymbol());
        event.setTitle(normalizeTitle(candidate.title()));
        event.setCategory(normalizeCategory(candidate.category()));
        event.setTone(normalizeTone(candidate.tone(), candidate.impactScore()));
        event.setImpactScore(clamp(candidate.impactScore(), -1, 1));
        event.setEventAt(candidate.eventAt());
        event.setSourceUrl(blankToNull(candidate.sourceUrl()));
        event.setSource(blankToDefault(candidate.source(), candidate.generatedBy()));
        event.setGeneratedBy(blankToDefault(candidate.generatedBy(), "SYSTEM"));
        return marketEventRepository.save(event);
    }

    private void apply(MarketEvent event, StockTarget target, MarketEventRequest request) {
        event.setStockTarget(target);
        event.setSymbol(target == null ? normalizeSymbol(request.symbol()) : target.getSymbol());
        event.setTitle(normalizeTitle(request.title()));
        event.setCategory(normalizeCategory(request.category()));
        event.setTone(normalizeTone(request.tone(), request.impactScore()));
        event.setImpactScore(clamp(request.impactScore(), -1, 1));
        event.setEventAt(request.eventAt());
        event.setSourceUrl(blankToNull(request.sourceUrl()));
        event.setSource(blankToNull(request.source()));
    }

    private List<MarketEventCandidate> safeProviderEvents(StockTarget target) {
        try {
            return marketDataService.fetchCorporateEvents(target.getSymbol());
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private List<MarketEventCandidate> memoEvents(StockTarget target) {
        return memoRepository.findTop30ByStockTargetOrderByCreatedAtDesc(target).stream()
                .filter(memo -> memo.getDueAt() != null)
                .map(memo -> new MarketEventCandidate(
                        memo.getTitle(),
                        "MEMO_REVIEW",
                        "warning",
                        0.1,
                        memo.getDueAt(),
                        memo.getSourceUrl(),
                        "투자 메모",
                        "MEMO"
                ))
                .toList();
    }

    private List<ThemeNewsItemDto> stockArticles(StockTarget target) {
        List<ThemeNewsItemDto> articles = new ArrayList<>();
        for (ThemeResearchRun run : themeResearchRunRepository.findTop80ByThemeWatch_Owner_IdOrderByCreatedAtDesc(currentUserService.requireUserId())) {
            for (ThemeNewsItemDto article : readArticles(run.getArticlesJson())) {
                if (matchesStockArticle(article, target)) {
                    articles.add(article);
                }
            }
        }
        return articles.stream()
                .sorted(Comparator.comparing(ThemeNewsItemDto::publishedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(30)
                .toList();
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

    private boolean matchesStockArticle(ThemeNewsItemDto article, StockTarget target) {
        String symbol = target.getSymbol().toUpperCase(Locale.ROOT);
        if (article.matchedSymbol() != null && article.matchedSymbol().equalsIgnoreCase(symbol)) {
            return true;
        }
        if (article.affectedSymbols() != null && article.affectedSymbols().stream().anyMatch(value -> value != null && value.equalsIgnoreCase(symbol))) {
            return true;
        }
        String text = "%s %s %s".formatted(nullToEmpty(article.title()), nullToEmpty(article.snippet()), nullToEmpty(article.source()))
                .toUpperCase(Locale.ROOT);
        return text.contains(symbol) || (target.getName() != null && text.contains(target.getName().toUpperCase(Locale.ROOT)));
    }

    private StockTarget target(Long targetId) {
        return stockTargetRepository.findByIdAndOwner(targetId, currentUserService.requireUser())
                .orElseThrow(() -> new IllegalArgumentException("종목을 찾을 수 없습니다."));
    }

    private String normalizeSymbol(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("이벤트 심볼은 필수입니다.");
        }
        String normalized = symbol.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9._=^\\-]+")) {
            throw new IllegalArgumentException("올바르지 않은 심볼입니다: " + symbol);
        }
        return normalized;
    }

    private String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("이벤트 제목은 필수입니다.");
        }
        return title.trim();
    }

    private String normalizeCategory(String category) {
        if (category == null || category.isBlank()) {
            return "GENERAL";
        }
        return category.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_\\-]", "_");
    }

    private String normalizeTone(String tone, Double score) {
        if (tone != null && !tone.isBlank()) {
            String normalized = tone.trim().toLowerCase(Locale.ROOT);
            if (List.of("positive", "warning", "danger", "neutral").contains(normalized)) {
                return normalized;
            }
        }
        if (score == null) {
            return "neutral";
        }
        if (score > 0.25) {
            return "positive";
        }
        if (score < -0.25) {
            return "danger";
        }
        return "warning";
    }

    private Double clamp(Double value, double min, double max) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return null;
        }
        return Math.max(min, Math.min(max, value));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
