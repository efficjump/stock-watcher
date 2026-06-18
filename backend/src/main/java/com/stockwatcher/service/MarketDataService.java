package com.stockwatcher.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockwatcher.config.AppProperties;
import com.stockwatcher.domain.MarketDataProviderStatus;
import com.stockwatcher.dto.CandleDto;
import com.stockwatcher.dto.MarketDataProviderStatusDto;
import com.stockwatcher.repository.MarketDataProviderStatusRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class MarketDataService {
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final String THREE_DAY_RANGE = "3d";

    private final AppProperties properties;
    private final SystemSettingService settings;
    private final MarketDataProviderStatusRepository providerStatusRepository;
    private final RestClient restClient;
    private final ConcurrentMap<String, Optional<String>> exactQuoteNameCache = new ConcurrentHashMap<>();

    public MarketDataService(
            AppProperties properties,
            SystemSettingService settings,
            MarketDataProviderStatusRepository providerStatusRepository,
            RestClient restClient
    ) {
        this.properties = properties;
        this.settings = settings;
        this.providerStatusRepository = providerStatusRepository;
        this.restClient = restClient;
    }

    public String resolveTradableSymbol(String symbol) {
        String normalizedSymbol = normalizeToken(symbol, "symbol", true);
        if (!normalizedSymbol.matches("\\d{6}")) {
            return normalizedSymbol;
        }

        List<String> candidates = List.of(normalizedSymbol + ".KS", normalizedSymbol + ".KQ");
        RuntimeException lastError = null;
        for (String candidate : candidates) {
            try {
                fetchSeries(candidate, "5d", "1d");
                return candidate;
            } catch (RuntimeException exception) {
                lastError = exception;
            }
        }
        throw new IllegalArgumentException(
                "한국 주식 코드 " + normalizedSymbol + "를 KOSPI(.KS) 또는 KOSDAQ(.KQ)에서 찾지 못했습니다.",
                lastError
        );
    }

    public MarketSeries fetchSeries(String symbol, String range, String interval) {
        String normalizedSymbol = normalizeToken(symbol, "symbol", true);
        String normalizedRange = normalizeToken(range, "range", false);
        String normalizedInterval = normalizeToken(interval, "interval", false);
        RuntimeException lastError = null;

        for (ProviderConfig provider : chartProviders(normalizedSymbol)) {
            long started = System.nanoTime();
            try {
                MarketSeries series = fetchSeriesFromProvider(provider, normalizedSymbol, providerRange(normalizedRange), normalizedInterval);
                recordProvider(provider, true, elapsedMillis(started), null);
                return trimSeries(series, normalizedRange);
            } catch (RuntimeException exception) {
                recordProvider(provider, false, elapsedMillis(started), exception.getMessage());
                lastError = exception;
            }
        }
        throw new IllegalStateException("사용 가능한 시장 데이터 provider가 없습니다: " + normalizedSymbol, lastError);
    }

    public List<MarketEventCandidate> fetchCorporateEvents(String symbol) {
        String normalizedSymbol = normalizeToken(symbol, "symbol", true);
        RuntimeException lastError = null;
        for (ProviderConfig provider : chartProviders(normalizedSymbol)) {
            long started = System.nanoTime();
            try {
                JsonNode result = fetchChartResult(provider, normalizedSymbol, "5y", "1d");
                List<MarketEventCandidate> events = parseCorporateEvents(result);
                recordProvider(provider, true, elapsedMillis(started), null);
                return events;
            } catch (RuntimeException exception) {
                recordProvider(provider, false, elapsedMillis(started), exception.getMessage());
                lastError = exception;
            }
        }
        if (lastError != null) {
            throw lastError;
        }
        return List.of();
    }

    public List<MarketDataProviderStatusDto> providerStatuses() {
        Map<String, MarketDataProviderStatus> persisted = new LinkedHashMap<>();
        providerStatusRepository.findAllByOrderByProviderNameAsc()
                .forEach(status -> persisted.put(status.getProviderKey(), status));
        Map<String, MarketDataProviderStatusDto> statuses = new LinkedHashMap<>();
        for (ProviderConfig provider : chartProviders(null)) {
            MarketDataProviderStatus status = persisted.remove(provider.key());
            statuses.put(provider.key(), status == null
                    ? new MarketDataProviderStatusDto(provider.key(), provider.name(), provider.url(), "READY", 0, 0, null, null, null)
                    : providerStatus(status));
        }
        persisted.values().stream().map(this::providerStatus).forEach(status -> statuses.put(status.providerKey(), status));
        return statuses.values().stream()
                .sorted(Comparator.comparing(MarketDataProviderStatusDto::providerName))
                .toList();
    }

    private MarketSeries fetchSeriesFromProvider(
            ProviderConfig provider,
            String normalizedSymbol,
            String normalizedRange,
            String normalizedInterval
    ) {
        JsonNode result = fetchChartResult(provider, normalizedSymbol, normalizedRange, normalizedInterval);
        JsonNode meta = result.path("meta");
        JsonNode quote = result.path("indicators").path("quote").path(0);
        JsonNode timestamps = result.path("timestamp");
        List<CandleDto> candles = new ArrayList<>();

        for (int i = 0; i < timestamps.size(); i++) {
            Double close = nullableDouble(quote.path("close").path(i));
            if (close == null) {
                continue;
            }
            candles.add(new CandleDto(
                    Instant.ofEpochSecond(timestamps.path(i).asLong()),
                    nullableDouble(quote.path("open").path(i)),
                    nullableDouble(quote.path("high").path(i)),
                    nullableDouble(quote.path("low").path(i)),
                    close,
                    nullableLong(quote.path("volume").path(i))
            ));
        }

        if (candles.isEmpty()) {
            throw new IllegalStateException("No usable candles were returned for " + normalizedSymbol + ".");
        }

        BigDecimal marketPrice = null;
        if (meta.hasNonNull("regularMarketPrice")) {
            marketPrice = BigDecimal.valueOf(meta.path("regularMarketPrice").asDouble());
        }
        BigDecimal previousClose = firstBigDecimal(meta, "chartPreviousClose", "regularMarketPreviousClose", "previousClose");
        Double marketChangePercent = nullableDouble(meta.path("regularMarketChangePercent"));

        return new MarketSeries(
                normalizedSymbol,
                textOrNull(meta.path("exchangeName")),
                textOrNull(meta.path("currency")),
                marketPrice,
                previousClose,
                marketChangePercent,
                candles
        );
    }

    private JsonNode fetchChartResult(ProviderConfig provider, String symbol, String range, String interval) {
        String url = chartUrl(provider, symbol, range, interval);

        JsonNode root = restClient.get()
                .uri(url)
                .retrieve()
                .body(JsonNode.class);

        if (root == null) {
            throw new IllegalStateException("Market provider returned an empty response.");
        }

        JsonNode error = root.path("chart").path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            throw new IllegalStateException(error.path("description").asText("Market provider error."));
        }

        JsonNode result = root.path("chart").path("result").path(0);
        if (result.isMissingNode()) {
            throw new IllegalStateException("No chart result was returned for " + symbol + ".");
        }
        return result;
    }

    public Optional<MarketSearchResult> searchBestQuote(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        String baseUrl = properties.getMarket().getYahooSearchBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return Optional.empty();
        }

        String url = UriComponentsBuilder
                .fromUriString(baseUrl)
                .queryParam("q", query.trim())
                .queryParam("quotesCount", 8)
                .queryParam("newsCount", 0)
                .build()
                .toUriString();

        try {
            JsonNode root = restClient.get()
                    .uri(url)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null) {
                return Optional.empty();
            }

            MarketSearchResult fallback = null;
            for (JsonNode quote : root.path("quotes")) {
                String symbol = textOrNull(quote.path("symbol"));
                if (symbol == null) {
                    continue;
                }
                String quoteType = textOrNull(quote.path("quoteType"));
                MarketSearchResult result = new MarketSearchResult(
                        symbol,
                        firstNonBlank(textOrNull(quote.path("longname")), textOrNull(quote.path("shortname"))),
                        textOrNull(quote.path("exchange")),
                        quoteType
                );
                if (fallback == null) {
                    fallback = result;
                }
                if (isTradableSecurity(quoteType)) {
                    return Optional.of(result);
                }
            }
            return Optional.ofNullable(fallback);
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public Optional<String> searchExactQuoteName(String symbol) {
        if (symbol == null || symbol.isBlank()) {
            return Optional.empty();
        }
        String normalizedSymbol;
        try {
            normalizedSymbol = normalizeToken(symbol, "symbol", true);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
        return exactQuoteNameCache.computeIfAbsent(normalizedSymbol, this::lookupExactQuoteName);
    }

    private Optional<String> lookupExactQuoteName(String normalizedSymbol) {
        return searchBestQuote(normalizedSymbol)
                .filter(result -> result.symbol() != null && result.symbol().equalsIgnoreCase(normalizedSymbol))
                .map(MarketSearchResult::name)
                .filter(name -> name != null && !name.isBlank());
    }

    private List<MarketEventCandidate> parseCorporateEvents(JsonNode result) {
        List<MarketEventCandidate> events = new ArrayList<>();
        JsonNode eventRoot = result.path("events");
        eventRoot.path("dividends").fields().forEachRemaining(entry -> {
            JsonNode dividend = entry.getValue();
            Instant eventAt = dividend.hasNonNull("date") ? Instant.ofEpochSecond(dividend.path("date").asLong()) : null;
            String amount = dividend.hasNonNull("amount") ? dividend.path("amount").asText() : "";
            events.add(new MarketEventCandidate(
                    amount.isBlank() ? "배당 이벤트" : "배당 " + amount,
                    "DIVIDEND",
                    "neutral",
                    0.15,
                    eventAt,
                    null,
                    "Yahoo Chart",
                    "PROVIDER"
            ));
        });
        eventRoot.path("splits").fields().forEachRemaining(entry -> {
            JsonNode split = entry.getValue();
            Instant eventAt = split.hasNonNull("date") ? Instant.ofEpochSecond(split.path("date").asLong()) : null;
            String numerator = split.hasNonNull("numerator") ? split.path("numerator").asText() : "";
            String denominator = split.hasNonNull("denominator") ? split.path("denominator").asText() : "";
            events.add(new MarketEventCandidate(
                    numerator.isBlank() || denominator.isBlank() ? "분할 이벤트" : "주식 분할 " + numerator + ":" + denominator,
                    "SPLIT",
                    "warning",
                    0.2,
                    eventAt,
                    null,
                    "Yahoo Chart",
                    "PROVIDER"
            ));
        });
        return events.stream()
                .filter(event -> event.eventAt() != null)
                .sorted(Comparator.comparing(MarketEventCandidate::eventAt))
                .toList();
    }

    private List<ProviderConfig> chartProviders(String symbol) {
        List<ProviderConfig> providers = new ArrayList<>();
        if (symbol == null || isKoreanEquitySymbol(symbol)) {
            providers.addAll(parseProviders(settings.value("market.koreaAtsChartProviderUrls", ""), "Nextrade ATS"));
        }
        providers.addAll(parseProviders(settings.value("market.chartProviderUrls", properties.getMarket().getYahooChartBaseUrl()), null));
        if (providers.isEmpty()) {
            providers.add(new ProviderConfig("Yahoo Chart", properties.getMarket().getYahooChartBaseUrl(), false));
        }
        return providers;
    }

    private List<ProviderConfig> parseProviders(String configured, String venueLabel) {
        List<ProviderConfig> providers = new ArrayList<>();
        for (String token : configured.split("[\\n;,]+")) {
            String value = token.trim();
            if (value.isBlank()) {
                continue;
            }
            String name = "provider-" + (providers.size() + 1);
            String url = value;
            int separator = value.indexOf('=');
            if (separator > 0 && separator < value.length() - 1) {
                name = value.substring(0, separator).trim();
                url = value.substring(separator + 1).trim();
            }
            String candidateUrl = url;
            if (!candidateUrl.isBlank() && providers.stream().noneMatch(provider -> provider.url().equals(candidateUrl))) {
                String providerName = name.isBlank() ? "provider-" + (providers.size() + 1) : name;
                providers.add(new ProviderConfig(providerName, candidateUrl, venueLabel != null));
            }
        }
        return providers;
    }

    private String chartUrl(ProviderConfig provider, String symbol, String range, String interval) {
        String template = provider.url();
        if (template.contains("{symbol}") || template.contains("{range}") || template.contains("{interval}")) {
            return template
                    .replace("{symbol}", UriUtils.encodePathSegment(symbol, StandardCharsets.UTF_8))
                    .replace("{range}", UriUtils.encodeQueryParam(range, StandardCharsets.UTF_8))
                    .replace("{interval}", UriUtils.encodeQueryParam(interval, StandardCharsets.UTF_8));
        }
        return UriComponentsBuilder
                .fromUriString(template)
                .pathSegment(symbol)
                .queryParam("range", range)
                .queryParam("interval", interval)
                .queryParam("includePrePost", provider.extendedHours())
                .queryParam("events", "div,splits")
                .build()
                .toUriString();
    }

    private String providerRange(String normalizedRange) {
        return THREE_DAY_RANGE.equals(normalizedRange) ? "5d" : normalizedRange;
    }

    private MarketSeries trimSeries(MarketSeries series, String normalizedRange) {
        if (!THREE_DAY_RANGE.equals(normalizedRange)) {
            return series;
        }
        List<CandleDto> candles = lastKoreanMarketDays(series.candles(), 3);
        if (candles.isEmpty()) {
            return series;
        }
        return new MarketSeries(
                series.symbol(),
                series.exchangeName(),
                series.currency(),
                series.regularMarketPrice(),
                series.previousClose(),
                series.regularMarketChangePercent(),
                candles
        );
    }

    private List<CandleDto> lastKoreanMarketDays(List<CandleDto> candles, int dayCount) {
        Set<LocalDate> dates = new LinkedHashSet<>();
        for (int index = candles.size() - 1; index >= 0 && dates.size() < dayCount; index -= 1) {
            dates.add(candles.get(index).time().atZone(KOREA_ZONE).toLocalDate());
        }
        return candles.stream()
                .filter(candle -> dates.contains(candle.time().atZone(KOREA_ZONE).toLocalDate()))
                .toList();
    }

    private boolean isKoreanEquitySymbol(String symbol) {
        return symbol.matches("\\d{6}") || symbol.endsWith(".KS") || symbol.endsWith(".KQ");
    }

    private void recordProvider(ProviderConfig provider, boolean success, long latencyMs, String error) {
        MarketDataProviderStatus status = providerStatusRepository.findById(provider.key())
                .orElseGet(() -> new MarketDataProviderStatus(provider.key(), provider.name(), provider.url()));
        status.setProviderName(provider.name());
        status.setProviderUrl(provider.url());
        status.setStatus(success ? "OK" : "FAILED");
        status.setLastLatencyMs(latencyMs);
        status.setLastCheckedAt(Instant.now());
        status.setLastError(success ? null : shorten(error, 1500));
        if (success) {
            status.setSuccessCount(status.getSuccessCount() + 1);
        } else {
            status.setFailureCount(status.getFailureCount() + 1);
        }
        providerStatusRepository.save(status);
    }

    private MarketDataProviderStatusDto providerStatus(MarketDataProviderStatus status) {
        return new MarketDataProviderStatusDto(
                status.getProviderKey(),
                status.getProviderName(),
                status.getProviderUrl(),
                status.getStatus(),
                status.getSuccessCount(),
                status.getFailureCount(),
                status.getLastLatencyMs(),
                status.getLastCheckedAt(),
                status.getLastError()
        );
    }

    private long elapsedMillis(long started) {
        return Math.max(0, (System.nanoTime() - started) / 1_000_000L);
    }

    private String normalizeToken(String value, String label, boolean uppercase) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String normalized = value.trim();
        if (!normalized.matches("[A-Za-z0-9._=^\\-]+")) {
            throw new IllegalArgumentException("Invalid " + label + ": " + value);
        }
        return uppercase ? normalized.toUpperCase(Locale.ROOT) : normalized;
    }

    private Double nullableDouble(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.asDouble();
    }

    private Long nullableLong(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.asLong();
    }

    private BigDecimal firstBigDecimal(JsonNode node, String... fields) {
        for (String field : fields) {
            if (node.hasNonNull(field)) {
                return BigDecimal.valueOf(node.path(field).asDouble());
            }
        }
        return null;
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText();
        return text.isBlank() ? null : text;
    }

    private boolean isTradableSecurity(String quoteType) {
        return "EQUITY".equalsIgnoreCase(quoteType) || "ETF".equalsIgnoreCase(quoteType);
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record ProviderConfig(String name, String url, boolean extendedHours) {
        private String key() {
            return url.toLowerCase(Locale.ROOT);
        }
    }
}
